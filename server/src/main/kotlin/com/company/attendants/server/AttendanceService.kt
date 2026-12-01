package com.company.attendants.server

import com.company.attendants.sync.CompanySetup
import com.company.attendants.data.repository.AttendanceStateSnapshot
import com.company.attendants.data.seed.DemoSeedData
import com.company.attendants.domain.model.Employee
import com.company.attendants.sync.AttendanceCommand
import com.company.attendants.sync.CommandEnvelope
import com.company.attendants.sync.CommandReducer
import com.company.attendants.sync.CommandResult
import com.company.attendants.sync.FaceCheckResponse
import com.company.attendants.sync.FaceVerifyResponse
import com.company.attendants.sync.LoginRequest
import com.company.attendants.sync.LoginResponse
import com.company.attendants.sync.SignupRequest
import com.company.attendants.sync.ManagementRules
import com.company.attendants.sync.SnapshotVisibility
import com.company.attendants.sync.SyncRequest
import com.company.attendants.sync.SyncResponse
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

class ApiException(val status: Int, override val message: String) : RuntimeException(message)

/**
 * Authoritative server logic. All mutations go through [CommandReducer] (same code as the app),
 * guarded by a mutex and persisted after every change.
 */
class AttendanceService(
    private val store: ServerStore,
    /** Empty-company settings, used only on first start (no saved data). null = demo company. */
    private val setup: CompanySetup? = null,
    private val timeZone: TimeZone = TimeZone.currentSystemDefault(),
    private val clock: Clock = Clock.System,
    /** Sign out a device that has not synced for this long. */
    private val sessionIdleMillis: Long = 30L * 24 * 3_600_000,
    /** Force a fresh sign-in after this long, even for active devices. */
    private val sessionMaxMillis: Long = 180L * 24 * 3_600_000,
    private val throttle: LoginThrottle = LoginThrottle({ clock.now().toEpochMilliseconds() }),
    /** Face photos (HR reference photos and check-in selfies). */
    val photos: PhotoStore = InMemoryPhotoStore(),
    /** Matches check-in selfies with the HR photo. Disabled = selfies are only kept for HR review. */
    val faceMatcher: FaceMatcher = DisabledFaceMatcher,
    /**
     * First start without company data: instead of the demo, wait for a sign-up from the app.
     * The app must send this code (shown in the server log), so nobody else can claim the server.
     */
    private val signupCode: String? = null
) {
    private val mutex = Mutex()
    private val loaded: ServerState? = store.load()

    /** What this start did: "loaded", "created-empty" or "created-demo". */
    val startMode: String = when {
        loaded != null -> if (loaded.setupPending) "awaiting-signup" else "loaded"
        setup != null -> "created-empty"
        signupCode != null -> "awaiting-signup"
        else -> "created-demo"
    }

    @Volatile
    private var state: ServerState = loaded?.let(::migrate) ?: initialState()

    init {
        store.save(state)
    }

    private fun today(): LocalDate = clock.now().toLocalDateTime(timeZone).date

    private fun nowLabel(): String {
        val dt = clock.now().toLocalDateTime(timeZone)
        return "${dt.date} ${dt.hour.toString().padStart(2, '0')}:${dt.minute.toString().padStart(2, '0')}"
    }

    /** First start: demo company, every PIN hashed, everything marked as synced. */
    private fun initialState(): ServerState {
        if (setup != null) {
            val problems = setup.problems()
            require(problems.isEmpty()) { "Invalid company setup: " + problems.joinToString(" ") }
            return ServerState(snapshot = secure(setup.toSnapshot(today(), nowLabel())))
        }
        if (signupCode != null) {
            return ServerState(snapshot = AttendanceStateSnapshot(companyName = "", today = today()), setupPending = true)
        }
        val seed = DemoSeedData.create(today()).let { s ->
            // Demo devices are fictional; real phones bind on their first sign-in.
            s.copy(employees = s.employees.map { it.copy(boundDeviceId = null) })
        }
        return ServerState(snapshot = secure(seed).markSynced())
    }

    private fun nowMillis() = clock.now().toEpochMilliseconds()

    /** Hash any plain PINs (e.g. data imported by hand) and move v1 plain-token sessions to hashed records. */
    private fun migrate(s: ServerState): ServerState {
        val t = nowMillis()
        val upgraded = s.sessions.entries.associate { (token, empId) ->
            PinHasher.sha256(token) to SessionRecord(empId, "", t, t)
        }
        return s.copy(snapshot = secure(s.snapshot), sessions = emptyMap(), sessionRecords = s.sessionRecords + upgraded)
    }

    private fun SessionRecord.isExpired(t: Long) =
        t - lastSeenMillis > sessionIdleMillis || t - createdAtMillis > sessionMaxMillis

    private fun liveSessions(t: Long) = state.sessionRecords.filterValues { !it.isExpired(t) }

    private fun secure(snapshot: AttendanceStateSnapshot) = snapshot.copy(
        employees = snapshot.employees.map {
            if (PinHasher.isHashed(it.pinCode)) it else it.copy(pinCode = PinHasher.hash(it.pinCode))
        }
    )

    private fun AttendanceStateSnapshot.markSynced() =
        copy(attendanceRecords = attendanceRecords.map { if (it.synced) it else it.copy(synced = true) })

    private fun viewFor(employee: Employee): AttendanceStateSnapshot =
        SnapshotVisibility.forViewer(state.snapshot, employee)
            .copy(today = today(), serverFaceMatching = faceMatcher.enabled)

    private fun commit(newState: ServerState) {
        state = newState
        store.save(newState)
    }

    suspend fun login(req: LoginRequest, clientAddress: String = "unknown"): LoginResponse = mutex.withLock {
        throttle.check(req.identifier, clientAddress)
        if (state.setupPending) throw ApiException(409, MSG_NO_COMPANY)
        val id = req.identifier.trim().lowercase()
        val emp = state.snapshot.employees.firstOrNull {
            it.employeeCode.lowercase() == id || it.email.lowercase() == id ||
                it.phone.replace(" ", "") == id.replace(" ", "")
        }
        if (emp == null || !PinHasher.verify(req.pin.trim(), emp.pinCode)) {
            throttle.recordFailure(req.identifier, clientAddress)
            throw ApiException(401, "Invalid credentials or PIN.")
        }
        throttle.recordSuccess(req.identifier)
        if (!emp.active) throw ApiException(403, "This account is deactivated. Contact HR.")
        if (req.deviceId.isBlank()) throw ApiException(400, "Device id is required.")

        // Anti-proxy device binding, enforced on the server.
        val bind = CommandReducer.apply(
            state.snapshot,
            CommandEnvelope("login-${PinHasher.newToken().take(12)}", emp.id, today(), nowLabel(),
                AttendanceCommand.BindDevice(emp.id, req.deviceId))
        )
        if (!bind.ok) throw ApiException(403, bind.message)

        val token = PinHasher.newToken()
        val t = nowMillis()
        val record = SessionRecord(emp.id, req.deviceId, t, t)
        commit(state.copy(snapshot = bind.snapshot, sessionRecords = liveSessions(t) + (PinHasher.sha256(token) to record)))
        val fresh = state.snapshot.employees.first { it.id == emp.id }
        LoginResponse(token = token, employeeId = emp.id, snapshot = viewFor(fresh))
    }

    /** True while the server has no company and waits for the first sign-up. */
    val needsSignup: Boolean get() = state.setupPending

    /**
     * Creates the company and its Super Admin (first start only), then signs that admin in.
     * Refused once a company exists, or with a wrong setup code (counted like a wrong PIN).
     */
    suspend fun signup(req: SignupRequest, clientAddress: String = "unknown"): LoginResponse {
        mutex.withLock {
            throttle.check("signup", clientAddress)
            if (!state.setupPending) throw ApiException(409, MSG_COMPANY_EXISTS)
            val expected = signupCode.orEmpty()
            if (expected.isEmpty() || !java.security.MessageDigest.isEqual(expected.toByteArray(), req.setupCode.trim().toByteArray())) {
                throttle.recordFailure("signup", clientAddress)
                throw ApiException(403, MSG_BAD_SETUP_CODE)
            }
            val problems = signupProblems(req)
            if (problems != null) throw ApiException(400, problems)
            if (req.deviceId.isBlank()) throw ApiException(400, "Device id is required.")
        }
        // PIN hashing is slow: done outside the lock.
        val setup = CompanySetup(
            companyName = req.companyName.trim(),
            adminCode = req.adminCode.trim().uppercase(),
            adminName = req.adminName.trim(),
            adminPin = PinHasher.hash(req.pin.trim()),
            currency = com.company.attendants.domain.model.CurrencyCode.fromCode(req.currency)
                ?: com.company.attendants.domain.model.CurrencyCode.BDT
        )
        mutex.withLock {
            if (!state.setupPending) throw ApiException(409, MSG_COMPANY_EXISTS)
            commit(state.copy(snapshot = setup.toSnapshot(today(), nowLabel()), setupPending = false))
        }
        throttle.recordSuccess("signup")
        return login(LoginRequest(setup.adminCode, req.pin.trim(), req.deviceId), clientAddress)
    }

    suspend fun logout(token: String) = mutex.withLock {
        val key = PinHasher.sha256(token)
        if (key in state.sessionRecords) commit(state.copy(sessionRecords = state.sessionRecords - key))
    }

    /** Returns the signed-in, active employee for a session token, or null (unknown / expired / deactivated). */
    suspend fun authenticate(token: String): Employee? = mutex.withLock {
        val key = PinHasher.sha256(token)
        val record = state.sessionRecords[key] ?: return@withLock null
        val t = nowMillis()
        if (record.isExpired(t)) {
            commit(state.copy(sessionRecords = state.sessionRecords - key))
            return@withLock null
        }
        val emp = state.snapshot.employees.firstOrNull { it.id == record.employeeId && it.active } ?: return@withLock null
        // Persist "last seen" at most hourly to avoid a disk write on every request.
        if (t - record.lastSeenMillis > 3_600_000) {
            commit(state.copy(sessionRecords = state.sessionRecords + (key to record.copy(lastSeenMillis = t))))
        }
        emp
    }

    /** Number of active sessions (for tests / monitoring). */
    fun sessionCount(employeeId: String): Int = state.sessionRecords.values.count { it.employeeId == employeeId }

    /** Applies queued commands from a device (in order, idempotently) and returns the fresh view. */
    suspend fun sync(actor: Employee, req: SyncRequest, token: String? = null): SyncResponse {
        if (req.commands.size > MAX_COMMANDS_PER_SYNC) {
            throw ApiException(413, "Too many changes in one request (max $MAX_COMMANDS_PER_SYNC).")
        }
        // Slow work happens BEFORE taking the lock: PIN hashing and face matching.
        val prepared = req.commands.map { prepare(actor, it) }
        return mutex.withLock { applyPrepared(actor, prepared, token?.let(PinHasher::sha256)) }
    }

    /** A command ready to apply, or the reason it is refused (+ an optional security alert for the audit log). */
    private class Prepared(
        val env: CommandEnvelope,
        val error: String? = null,
        val alert: AttendanceCommand.RecordAudit? = null
    )

    private fun prepare(actor: Employee, incoming: CommandEnvelope): Prepared {
        // Never trust the actor id sent by the device: it is always the session owner.
        val owned = incoming.copy(actorId = actor.id)
        return when (val c = incoming.command) {
            // PINs arrive plain (over HTTPS): validate, then hash.
            is AttendanceCommand.CreateEmployee -> ManagementRules.validatePin(c.pin)
                ?.let { Prepared(owned, it) } ?: Prepared(owned.copy(command = c.copy(pin = PinHasher.hash(c.pin))))
            is AttendanceCommand.SetEmployeePin -> ManagementRules.validatePin(c.pin)
                ?.let { Prepared(owned, it) } ?: Prepared(owned.copy(command = c.copy(pin = PinHasher.hash(c.pin))))
            is AttendanceCommand.CheckIn -> prepareFace(owned, c.employeeId, c.selfiePhotoId, "Check-in") { score ->
                c.copy(faceMatchScore = score)
            }
            is AttendanceCommand.CheckOut -> prepareFace(owned, c.employeeId, c.selfiePhotoId, "Check-out") { score ->
                c.copy(faceMatchScore = score)
            }
            is AttendanceCommand.ToggleBreak ->
                if (!state.snapshot.breakFaceVerificationRequired) Prepared(owned.copy(command = c.copy(faceMatchScore = null)))
                else prepareFace(owned, c.employeeId, c.selfiePhotoId, "Break") { score -> c.copy(faceMatchScore = score) }
            is AttendanceCommand.EnrollFace -> {
                if (!faceMatcher.enabled) return Prepared(owned)
                val bytes = photos.get(c.photoId) ?: return Prepared(owned, MSG_PHOTO_NOT_UPLOADED)
                val check = faceMatcher.check(bytes)
                if (check.ok) Prepared(owned) else Prepared(owned, check.message)
            }
            else -> Prepared(owned)
        }
    }

    /**
     * Anti-proxy rule for check-in AND check-out: the live selfie must match the photo HR registered
     * for the employee. No match = refused (and a security alert in the audit log).
     */
    private fun prepareFace(
        owned: CommandEnvelope,
        employeeId: String,
        selfiePhotoId: String?,
        what: String,
        withScore: (Double?) -> AttendanceCommand
    ): Prepared {
        // Only the server may set the match score.
        val clean = owned.copy(command = withScore(null))
        val snap = state.snapshot
        if (!faceMatcher.enabled || !snap.faceVerificationRequired) return Prepared(clean)
        val emp = snap.employees.firstOrNull { it.id == employeeId } ?: return Prepared(clean)
        val selfieId = selfiePhotoId ?: return Prepared(clean, MSG_SELFIE_REQUIRED)
        val refId = emp.facePhotoId ?: return Prepared(clean, FaceMatcher.MSG_NO_REFERENCE)
        val reference = photos.get(refId) ?: return Prepared(clean, FaceMatcher.MSG_NO_REFERENCE)
        val live = photos.get(selfieId) ?: return Prepared(clean, MSG_PHOTO_NOT_UPLOADED)
        val result = faceMatcher.match(refId, reference, live)
        return when (result.outcome) {
            FaceOutcome.MATCH -> Prepared(owned.copy(command = withScore(result.score)))
            FaceOutcome.MISMATCH -> Prepared(
                clean, result.message,
                AttendanceCommand.RecordAudit(
                    "FACE_MISMATCH", "${emp.fullName} (${emp.employeeCode})",
                    "$what blocked: live photo does not match the HR photo (score ${result.score}). Photo: $selfieId"
                )
            )
            else -> Prepared(clean, result.message)
        }
    }

    /** HR: is this a usable reference photo? */
    fun checkFacePhoto(bytes: ByteArray): FaceCheckResponse {
        if (!faceMatcher.enabled) return FaceCheckResponse(true, 1, FaceMatcher.MSG_UNAVAILABLE, enabled = false)
        val r = faceMatcher.check(bytes)
        return FaceCheckResponse(r.ok, r.faceCount, r.message)
    }

    /** Employee: does this live photo match my HR photo? (Instant answer on the phone; sync checks again.) */
    fun verifyFace(actor: Employee, bytes: ByteArray): FaceVerifyResponse {
        if (!faceMatcher.enabled) return FaceVerifyResponse(enabled = false, match = false, message = FaceMatcher.MSG_UNAVAILABLE)
        val refId = state.snapshot.employees.firstOrNull { it.id == actor.id }?.facePhotoId
        val reference = refId?.let(photos::get)
            ?: return FaceVerifyResponse(enabled = true, match = false, message = FaceMatcher.MSG_NO_REFERENCE)
        val r = faceMatcher.match(refId, reference, bytes)
        return FaceVerifyResponse(enabled = true, match = r.isMatch, score = r.score, message = r.message)
    }

    private fun applyPrepared(
        actor: Employee,
        prepared: List<Prepared>,
        currentSessionKey: String?
    ): SyncResponse {
        var snapshot = state.snapshot
        // Employees whose other devices must sign in again (device reset, PIN change, deactivation).
        val revoke = mutableSetOf<String>()
        val applied = state.appliedCommandIds.toMutableList()
        val appliedSet = applied.toHashSet()
        val results = prepared.map { p ->
            val env = p.env
            if (env.id in appliedSet) return@map CommandResult(env.id, true, "Already applied.")
            p.error?.let { error ->
                p.alert?.let { alert ->
                    snapshot = CommandReducer.apply(snapshot, env.copy(id = "${env.id}-alert", command = alert)).snapshot
                }
                return@map CommandResult(env.id, false, error)
            }
            val currentActor = snapshot.employees.firstOrNull { it.id == actor.id }
                ?: return@map CommandResult(env.id, false, "Account no longer exists.")
            CommandReducer.authorize(snapshot, currentActor, env.command)?.let { denied ->
                return@map CommandResult(env.id, false, denied)
            }
            val outcome = CommandReducer.apply(snapshot, env)
            snapshot = outcome.snapshot
            if (outcome.ok) when (val c = env.command) {
                is AttendanceCommand.ResetDevice -> revoke += c.employeeId
                is AttendanceCommand.SetEmployeePin -> revoke += c.employeeId
                is AttendanceCommand.SetEmployeeActive -> if (!c.active) revoke += c.employeeId
                else -> Unit
            }
            applied += env.id
            appliedSet += env.id
            CommandResult(env.id, outcome.ok, outcome.message)
        }
        if (prepared.isNotEmpty()) {
            val sessions = state.sessionRecords.filter { (key, s) -> s.employeeId !in revoke || key == currentSessionKey }
            commit(
                state.copy(
                    snapshot = snapshot.markSynced(),
                    appliedCommandIds = applied.takeLast(MAX_REMEMBERED_COMMANDS),
                    sessionRecords = sessions
                )
            )
        }
        val viewer = state.snapshot.employees.firstOrNull { it.id == actor.id }
            ?: throw ApiException(401, "Account no longer exists.")
        return SyncResponse(snapshot = viewFor(viewer), results = results, serverTime = nowLabel())
    }

    companion object {
        const val MAX_REMEMBERED_COMMANDS = 20_000
        const val MAX_COMMANDS_PER_SYNC = 200
        const val MSG_NO_COMPANY = "No company on this server yet. Choose Management and create your company first."
        const val MSG_COMPANY_EXISTS = "This server already has a company. Sign in instead."
        const val MSG_BAD_SETUP_CODE = "Wrong setup code. It is shown in the server log on first start."

        /** Same checks the app shows; null = OK. */
        fun signupProblems(req: SignupRequest): String? = when {
            req.companyName.isBlank() -> "Company name is required."
            req.adminName.isBlank() -> "Your name is required."
            req.adminCode.isBlank() || req.adminCode.contains(' ') -> "Admin ID must not be empty or contain spaces."
            else -> ManagementRules.validatePin(req.pin.trim())
        }

        const val MSG_SELFIE_REQUIRED = "A live face photo is required for attendance."
        const val MSG_PHOTO_NOT_UPLOADED = "The photo did not reach the server. Please try again."
    }
}
