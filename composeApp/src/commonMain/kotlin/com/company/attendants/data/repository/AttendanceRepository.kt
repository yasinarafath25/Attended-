package com.company.attendants.data.repository

import com.company.attendants.sync.FaceCheckResponse
import com.company.attendants.sync.FaceVerifyResponse
import com.company.attendants.core.platform.BiometricAuthResult
import com.company.attendants.core.platform.ExportResult
import com.company.attendants.core.platform.PlatformBridge
import com.company.attendants.core.storage.InMemoryKeyValueStore
import com.company.attendants.core.storage.KeyValueStore
import com.company.attendants.core.storage.StorageKeys
import com.company.attendants.data.remote.ApiFailure
import com.company.attendants.data.remote.AttendanceApiClient
import com.company.attendants.data.seed.DemoSeedData
import com.company.attendants.domain.engine.AttendanceAndPayrollEngine
import com.company.attendants.domain.engine.EosbResult
import com.company.attendants.domain.model.AssetCategory
import com.company.attendants.domain.model.AttendanceStatus
import com.company.attendants.domain.model.DocumentExpiryAlert
import com.company.attendants.domain.model.Employee
import com.company.attendants.domain.model.HrLetter
import com.company.attendants.domain.model.HrLetterType
import com.company.attendants.domain.model.NotificationChannel
import com.company.attendants.domain.model.PayrollSlip
import com.company.attendants.domain.model.RequestStatus
import com.company.attendants.domain.model.RequestType
import com.company.attendants.domain.model.UserRole
import com.company.attendants.domain.model.VerificationMethod
import com.company.attendants.sync.AttendanceCommand
import com.company.attendants.sync.CommandEnvelope
import com.company.attendants.sync.CommandReducer
import com.company.attendants.sync.CsvImportPreview
import com.company.attendants.sync.EmployeeCsv
import com.company.attendants.sync.EmployeeProfile
import com.company.attendants.domain.model.Shift
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.builtins.ListSerializer

/** What the sync indicator shows. */
data class SyncStatus(
    val serverMode: Boolean = false,
    val serverUrl: String = "",
    val pendingCount: Int = 0,
    val isSyncing: Boolean = false,
    val lastSyncLabel: String? = null,
    val lastError: String? = null
)

/** Result of a sync round-trip; [sessionExpired] means the user must sign in again. */
data class SyncReport(
    val ok: Boolean,
    val message: String,
    val sessionExpired: Boolean = false
)

/**
 * Single source of truth for app data.
 *
 * Every change is a [AttendanceCommand] applied locally with [CommandReducer] (instant, works offline).
 * - Demo mode (no server URL): data lives only on this device.
 * - Server mode: commands are also queued (persisted) and pushed to the server on [syncNow];
 *   the server's answer replaces local data, then still-unsent commands are re-applied on top.
 */
class AttendanceRepository(
    private val platformBridge: PlatformBridge,
    private val store: KeyValueStore = InMemoryKeyValueStore(),
    persistenceScope: CoroutineScope? = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val apiFactory: (String) -> AttendanceApiClient = { AttendanceApiClient(it) }
) {
    private val timeZone = TimeZone.currentSystemDefault()
    private val todayDate: LocalDate = Clock.System.now().toLocalDateTime(timeZone).date

    private var serverUrl: String = store.getString(StorageKeys.SERVER_URL).orEmpty()
    private var sessionToken: String? = store.getString(StorageKeys.SERVER_TOKEN)
    private var pending: List<CommandEnvelope> = loadQueue()
    private val syncMutex = Mutex()

    val isServerMode: Boolean get() = serverUrl.isNotBlank()

    private val _state = MutableStateFlow(loadPersistedOrSeed())
    val state: StateFlow<AttendanceStateSnapshot> = _state.asStateFlow()

    private val _syncStatus = MutableStateFlow(SyncStatus(isServerMode, serverUrl, pending.size))
    val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    init {
        // Persist every change (conflated so bursts of updates write only the latest snapshot).
        persistenceScope?.launch {
            _state.drop(1).conflate().collect { persist(it) }
        }
    }

    // ---------------------------------------------------------------- storage

    private val snapshotKey get() = if (isServerMode) StorageKeys.SERVER_SNAPSHOT else StorageKeys.SNAPSHOT

    /** Loads the saved snapshot; falls back to demo seed data on first launch or corrupt data. */
    private fun loadPersistedOrSeed(): AttendanceStateSnapshot {
        val saved = store.getString(snapshotKey)?.let { raw ->
            runCatching { SnapshotJson.decodeFromString(AttendanceStateSnapshot.serializer(), raw) }.getOrNull()
        }
        val base = saved ?: if (isServerMode) emptySnapshot() else DemoSeedData.create(todayDate)
        return base.copy(today = todayDate, activeMonthLabel = monthLabel(todayDate))
    }

    private fun emptySnapshot() = AttendanceStateSnapshot(today = todayDate)

    /** Writes the given snapshot to the persistent store immediately. */
    fun persist(snapshot: AttendanceStateSnapshot = _state.value) {
        runCatching {
            store.putString(snapshotKey, SnapshotJson.encodeToString(AttendanceStateSnapshot.serializer(), snapshot))
        }
    }

    private fun loadQueue(): List<CommandEnvelope> =
        store.getString(StorageKeys.SYNC_QUEUE)?.let { raw ->
            runCatching { SnapshotJson.decodeFromString(queueSerializer, raw) }.getOrNull()
        } ?: emptyList()

    private fun saveQueue() {
        store.putString(StorageKeys.SYNC_QUEUE, SnapshotJson.encodeToString(queueSerializer, pending))
        _syncStatus.update { it.copy(pendingCount = pending.size) }
    }

    /** Wipes all saved data and reloads the demo company (demo mode only). */
    fun resetToDemoData() {
        store.remove(StorageKeys.SNAPSHOT)
        store.remove(StorageKeys.LOCAL_COMPANY)
        if (!isServerMode) {
            _state.value = DemoSeedData.create(todayDate).copy(activeMonthLabel = monthLabel(todayDate))
        }
    }

    private fun monthLabel(date: LocalDate): String =
        date.month.name.lowercase().replaceFirstChar { it.uppercase() } + " " + date.year

    // ---------------------------------------------------------------- time & ids

    val currentDeviceId: String
        get() = platformBridge.getStableDeviceId()

    fun currentMinuteOfDay(): Int {
        val dt = Clock.System.now().toLocalDateTime(timeZone)
        return dt.hour * 60 + dt.minute
    }

    fun currentTimeLabel(): String {
        val dt = Clock.System.now().toLocalDateTime(timeZone)
        return "${dt.date} ${dt.hour.toString().padStart(2, '0')}:${dt.minute.toString().padStart(2, '0')}"
    }

    private var idSeq = 0

    /** Globally unique: device + time (base36) + in-process counter. */
    private fun nextCommandId(): String {
        idSeq += 1
        val stamp = Clock.System.now().toEpochMilliseconds().toString(36).uppercase()
        val device = currentDeviceId.takeLast(4).uppercase()
        return "$device$stamp$idSeq"
    }

    // ---------------------------------------------------------------- command pipeline

    /**
     * Applies a command locally and, in server mode, queues it for upload.
     * Returns (ok, message) for the UI banner.
     */
    fun dispatch(actorId: String, command: AttendanceCommand): Pair<Boolean, String> {
        val before = _state.value
        val actor = before.employees.firstOrNull { it.id == actorId }
            ?: return false to "Please sign in again."
        CommandReducer.authorize(before, actor, command)?.let { return false to it }

        val env = CommandEnvelope(nextCommandId(), actorId, todayDate, currentTimeLabel(), command)
        val outcome = CommandReducer.apply(before, env)
        if (outcome.snapshot != before) {
            _state.value = localFinish(outcome.snapshot)
            if (isServerMode) {
                pending = pending + env
                saveQueue()
            }
        }
        return outcome.ok to outcome.message
    }

    /** Demo mode has no server: records count as synced unless the "offline" switch is on. */
    private fun localFinish(s: AttendanceStateSnapshot): AttendanceStateSnapshot = when {
        // Server mode: PINs are verified on the server only, never kept in local data.
        isServerMode -> s.copy(employees = s.employees.map { if (it.pinCode.isEmpty()) it else it.copy(pinCode = "") })
        s.offlineModeSimulated -> s
        else -> s.copy(attendanceRecords = s.attendanceRecords.map { if (it.synced) it else it.copy(synced = true) })
    }

    // ---------------------------------------------------------------- server connection

    /** Sets (or clears, with blank) the server URL. Switching mode loads that mode's cached data. */
    fun configureServer(url: String) {
        val clean = url.trim().trimEnd('/')
        if (clean == serverUrl) return
        if (pending.isNotEmpty()) return // never drop unsent punches by switching servers
        serverUrl = clean
        if (clean.isBlank()) store.remove(StorageKeys.SERVER_URL) else store.putString(StorageKeys.SERVER_URL, clean)
        clearSession()
        _state.value = loadPersistedOrSeed()
        _syncStatus.value = SyncStatus(isServerMode, serverUrl, pending.size)
    }

    private fun clearSession() {
        sessionToken = null
        store.remove(StorageKeys.SERVER_TOKEN)
    }

    /** Server login. Returns the signed-in employee or throws with a user-readable message. */
    suspend fun serverLogin(identifier: String, pin: String): Employee =
        acceptLogin(serverCall { apiFactory(serverUrl).login(identifier, pin, currentDeviceId) })

    /** Creates the company on the server (first start only) and signs its first admin in. */
    suspend fun serverSignup(form: com.company.attendants.sync.CompanySetup, setupCode: String): Employee =
        acceptLogin(serverCall {
            apiFactory(serverUrl).signup(
                com.company.attendants.sync.SignupRequest(
                    companyName = form.companyName,
                    adminName = form.adminName,
                    adminCode = form.adminCode,
                    pin = form.adminPin,
                    deviceId = currentDeviceId,
                    setupCode = setupCode,
                    currency = form.currency.code
                )
            )
        })

    /** True once a company was created on this phone (local mode). */
    val hasLocalCompany: Boolean get() = store.getString(StorageKeys.LOCAL_COMPANY) == "true"

    /** Local mode (no server): replaces the demo data with a new, empty company on this phone. */
    fun createLocalCompany(form: com.company.attendants.sync.CompanySetup): Employee {
        val snap = form.toSnapshot(todayDate, currentTimeLabel())
        _state.value = snap.copy(activeMonthLabel = monthLabel(todayDate))
        persist()
        store.putString(StorageKeys.LOCAL_COMPANY, "true")
        return snap.employees.first()
    }

    private suspend fun <T> serverCall(block: suspend () -> T): T = try {
        block()
    } catch (e: ApiFailure) {
        throw IllegalStateException(e.message)
    } catch (e: Exception) {
        throw IllegalStateException("Cannot reach server at $serverUrl (${e.message ?: "network error"})")
    }

    private fun acceptLogin(res: com.company.attendants.sync.LoginResponse): Employee {
        sessionToken = res.token
        store.putString(StorageKeys.SERVER_TOKEN, res.token)
        _state.value = res.snapshot.copy(today = todayDate, activeMonthLabel = monthLabel(todayDate))
        persist()
        _syncStatus.update { it.copy(lastSyncLabel = currentTimeLabel(), lastError = null) }
        return res.snapshot.employees.first { it.id == res.employeeId }
    }

    val hasPendingCommands: Boolean get() = pending.isNotEmpty()

    /** Signs out of the server. Refuses while unsent commands exist so no punch is lost. */
    suspend fun serverLogout(): Boolean {
        if (pending.isNotEmpty()) return false
        sessionToken?.let { token -> runCatching { apiFactory(serverUrl).logout(token) } }
        clearSession()
        return true
    }

    /** Push queued commands, pull fresh data. Safe to call often; concurrent calls are serialized. */
    suspend fun syncNow(): SyncReport = syncMutex.withLock {
        if (!isServerMode) return SyncReport(false, "Demo mode: no server configured.")
        val token = sessionToken ?: return SyncReport(false, "Not signed in to server.", sessionExpired = true)
        if (_state.value.offlineModeSimulated) return SyncReport(false, "Offline mode is on.")

        _syncStatus.update { it.copy(isSyncing = true) }
        // Selfies first, so the server has every photo a queued check-in refers to.
        val photosOk = try {
            uploadPendingPhotos(token)
        } catch (e: ApiFailure) {
            _syncStatus.update { it.copy(isSyncing = false, lastError = e.message) }
            clearSession()
            return SyncReport(false, e.message, sessionExpired = true)
        }
        if (!photosOk) {
            val msg = "Offline — ${pending.size} change(s) and ${photos.pendingUploads.size} photo(s) waiting to sync."
            _syncStatus.update { it.copy(isSyncing = false, lastError = msg) }
            return SyncReport(false, msg)
        }
        var sentTotal = 0
        val rejected = mutableListOf<String>()
        // Large queues (e.g. a CSV import) go up in batches so no single request runs too long.
        do {
            val batch = pending.take(MAX_SYNC_BATCH)
            val res = try {
                apiFactory(serverUrl).sync(token, batch)
            } catch (e: ApiFailure) {
                _syncStatus.update { it.copy(isSyncing = false, lastError = e.message) }
                if (e.status == 401) clearSession()
                return SyncReport(false, e.message, sessionExpired = e.status == 401)
            } catch (e: Exception) {
                val msg = "Offline — ${pending.size} change(s) waiting to sync."
                _syncStatus.update { it.copy(isSyncing = false, lastError = msg) }
                return SyncReport(false, if (sentTotal > 0) "Synced $sentTotal, then lost connection. $msg" else msg)
            }

            // Everything in the batch was processed by the server (accepted or rejected).
            val sentIds = batch.map { it.id }.toSet()
            pending = pending.filterNot { it.id in sentIds }
            saveQueue()
            sentTotal += batch.size
            rejected += res.results.filter { !it.ok }.map { it.message }

            // Server data + any commands still waiting (not yet sent, or created during the request).
            var merged = res.snapshot.copy(
                today = todayDate,
                activeMonthLabel = monthLabel(todayDate),
                offlineModeSimulated = _state.value.offlineModeSimulated
            )
            for (env in pending) merged = CommandReducer.apply(merged, env).snapshot
            _state.value = localFinish(merged)
            _syncStatus.update { it.copy(lastSyncLabel = res.serverTime.ifBlank { currentTimeLabel() }, lastError = null) }
        } while (batch.isNotEmpty() && pending.isNotEmpty())

        _syncStatus.update { it.copy(isSyncing = false) }
        return when {
            rejected.isNotEmpty() -> SyncReport(false, "Server rejected: ${rejected.distinct().joinToString("; ")}")
            sentTotal == 0 -> SyncReport(true, "Up to date.")
            else -> SyncReport(true, "Synced $sentTotal change(s) with server.")
        }
    }

    /** How many employees an import would add (and the row problems), without changing data. */
    fun previewEmployeeCsv(text: String, actorId: String): CsvImportPreview? {
        val snap = _state.value
        val actor = snap.employees.firstOrNull { it.id == actorId } ?: return null
        return EmployeeCsv.preview(text, snap, actor)
    }

    /** Adds every ready row of [preview]. Returns (added, failed messages). */
    fun importEmployees(preview: CsvImportPreview, actorId: String): Pair<Int, List<String>> {
        var added = 0
        val failed = mutableListOf<String>()
        for (row in preview.readyRows) {
            val (ok, msg) = dispatch(actorId, AttendanceCommand.CreateEmployee(row.profile!!, row.pin))
            if (ok) added++ else failed += "Line ${row.line}: $msg"
        }
        if (added > 0) {
            dispatch(actorId, AttendanceCommand.RecordAudit("EMPLOYEES_IMPORTED", "$added employee(s)", "CSV import"))
        }
        return added to failed
    }

    fun employeeCsvTemplate(): String = EmployeeCsv.template(_state.value)

    fun exportTextFile(fileName: String, content: String, mimeType: String) =
        platformBridge.exportAndShareTextFile(fileName, content, mimeType)

    suspend fun pickTextFile(): String? = platformBridge.pickTextFile()

    // ---------------------------------------------------------------- demo-mode auth

    fun findEmployeeByCredentials(identifier: String, pin: String): Employee? {
        val clean = identifier.trim().lowercase()
        return _state.value.employees.firstOrNull {
            (it.employeeCode.lowercase() == clean ||
                it.email.lowercase() == clean ||
                it.phone.replace(" ", "") == clean.replace(" ", "")) &&
                it.active && pin.isNotBlank() && it.pinCode == pin.trim()
        }
    }

    /** Demo mode device binding. Returns (allowed, boundDeviceId). */
    fun bindDeviceIfNeeded(employeeId: String): Pair<Boolean, String> {
        val (ok, _) = dispatch(employeeId, AttendanceCommand.BindDevice(employeeId, currentDeviceId))
        val bound = _state.value.employees.firstOrNull { it.id == employeeId }?.boundDeviceId ?: currentDeviceId
        return ok to bound
    }

    fun toggleOfflineMode(enabled: Boolean) {
        _state.update { it.copy(offlineModeSimulated = enabled) }
    }

    /** Demo mode: mark offline-queued records as synced. */
    fun syncPendingRecords(actorId: String): Int {
        val count = _state.value.attendanceRecords.count { !it.synced }
        _state.update { it.copy(offlineModeSimulated = false) }
        if (count == 0) return 0
        dispatch(actorId, AttendanceCommand.RecordAudit("OFFLINE_SYNC", "$count record(s)", "Synced queued offline punches."))
        _state.update { s -> s.copy(attendanceRecords = s.attendanceRecords.map { it.copy(synced = true) }) }
        return count
    }

    // ---------------------------------------------------------------- attendance

    suspend fun performBiometricAuth(title: String, subtitle: String): BiometricAuthResult =
        platformBridge.authenticateBiometric(title, subtitle)

    // ---------------------------------------------------------------- face photos

    private val photos = PhotoCache(store)

    val supportsFaceCapture: Boolean get() = platformBridge.supportsFaceCapture

    /** Stores a selfie on the phone (queued for upload in server mode) and returns its id. */
    fun saveSelfie(jpeg: ByteArray): String {
        val id = "PH-" + nextCommandId()
        photos.put(id, jpeg, needsUpload = isServerMode)
        return id
    }

    /** Photo from the phone, or downloaded from the server (HR review). null if unavailable. */
    suspend fun loadPhoto(id: String): ByteArray? {
        photos.get(id)?.let { return it }
        if (!isServerMode) return null
        val token = sessionToken ?: return null
        val bytes = runCatching { apiFactory(serverUrl).downloadPhoto(token, id) }.getOrNull() ?: return null
        photos.put(id, bytes, needsUpload = false)
        return bytes
    }

    /** Uploads queued selfies. Returns false if the network failed (sync stops and retries later). */
    private suspend fun uploadPendingPhotos(token: String): Boolean {
        for (id in photos.pendingUploads) {
            val bytes = photos.get(id)
            if (bytes == null) {
                photos.markUploaded(id)
                continue
            }
            try {
                apiFactory(serverUrl).uploadPhoto(token, id, bytes)
                photos.markUploaded(id)
            } catch (e: ApiFailure) {
                if (e.status == 401) throw e
                photos.markUploaded(id) // rejected (bad image): don't block sync forever
            } catch (e: Exception) {
                return false
            }
        }
        return true
    }

    val supportsImagePick: Boolean get() = platformBridge.supportsImagePick

    /** Gallery photo for an employee's face photo (upright JPEG), or null if cancelled. */
    suspend fun pickFacePhoto(): ByteArray? = platformBridge.pickImageJpeg(640)

    /** HR: asks the server whether the photo has one clear face. null = no server / no internet. */
    suspend fun checkFacePhotoOnline(jpeg: ByteArray): FaceCheckResponse? {
        if (!isServerMode) return null
        val token = sessionToken ?: return null
        return runCatching { apiFactory(serverUrl).checkFace(token, jpeg) }.getOrNull()
    }

    /** Employee: instant "is this me?" against the HR photo. null = no server / no internet (checked at sync). */
    suspend fun verifyFaceOnline(jpeg: ByteArray): FaceVerifyResponse? {
        if (!isServerMode) return null
        val token = sessionToken ?: return null
        return runCatching { apiFactory(serverUrl).verifyFace(token, jpeg) }.getOrNull()
    }

    /** HR registers the employee's face photo; it is uploaded with the next sync. */
    fun enrollFace(employeeId: String, jpeg: ByteArray, actorId: String): Pair<Boolean, String> {
        val id = saveSelfie(jpeg)
        return dispatch(actorId, AttendanceCommand.EnrollFace(employeeId, id))
    }

    fun reviewFace(recordId: String, approved: Boolean, actorId: String) =
        dispatch(actorId, AttendanceCommand.ReviewFace(recordId, approved))

    fun resetFace(employeeId: String, actorId: String) =
        dispatch(actorId, AttendanceCommand.ResetFace(employeeId))

    fun setFaceVerification(required: Boolean, actorId: String) =
        dispatch(actorId, AttendanceCommand.SetFaceVerification(required))

    fun setBreakFaceVerification(required: Boolean, actorId: String) =
        dispatch(actorId, AttendanceCommand.SetBreakFaceVerification(required))

    suspend fun checkIn(
        employeeId: String,
        actorId: String,
        verificationMethod: VerificationMethod,
        isFieldRemote: Boolean = false,
        simulateMockGps: Boolean = false,
        note: String = "",
        selfiePhotoId: String? = null,
        livenessPassed: Boolean = false
    ): Pair<Boolean, String> {
        val snap = _state.value
        val emp = snap.employees.firstOrNull { it.id == employeeId } ?: return false to "Employee not found"
        val branch = snap.branches.firstOrNull { it.id == emp.branchId } ?: snap.branches.firstOrNull()
            ?: return false to "No branch configured."
        val fix = platformBridge.captureCurrentLocation(branch.latitude, branch.longitude)
        val (ok, msg) = dispatch(
            actorId,
            AttendanceCommand.CheckIn(
                employeeId = employeeId,
                minuteOfDay = currentMinuteOfDay(),
                verificationMethod = verificationMethod,
                latitude = fix.latitude,
                longitude = fix.longitude,
                isMockLocation = fix.isMock || simulateMockGps,
                isFieldRemote = isFieldRemote,
                note = note,
                selfiePhotoId = selfiePhotoId,
                livenessPassed = livenessPassed
            )
        )
        val queued = ok && (_state.value.offlineModeSimulated || isServerMode)
        return ok to (if (queued && _state.value.offlineModeSimulated) "$msg (Saved offline)" else msg)
    }

    fun toggleBreak(
        employeeId: String,
        actorId: String = employeeId,
        selfiePhotoId: String? = null,
        livenessPassed: Boolean = false,
        verificationMethod: VerificationMethod? = null
    ): Pair<Boolean, String> =
        dispatch(
            actorId,
            AttendanceCommand.ToggleBreak(employeeId, currentMinuteOfDay(), selfiePhotoId, livenessPassed, verificationMethod)
        )

    fun checkOut(
        employeeId: String,
        actorId: String = employeeId,
        selfiePhotoId: String? = null,
        livenessPassed: Boolean = false,
        verificationMethod: VerificationMethod? = null
    ): Pair<Boolean, String> =
        dispatch(
            actorId,
            AttendanceCommand.CheckOut(employeeId, currentMinuteOfDay(), selfiePhotoId, livenessPassed, verificationMethod)
        )

    // ---------------------------------------------------------------- requests & admin actions

    fun submitRequest(
        employeeId: String,
        type: RequestType,
        title: String,
        reason: String,
        startDate: LocalDate,
        endDate: LocalDate,
        hours: Double? = null,
        amount: Double? = null,
        attachmentName: String? = null
    ): Pair<Boolean, String> = dispatch(
        employeeId,
        AttendanceCommand.SubmitRequest(employeeId, type, title, reason, startDate, endDate, hours, amount, attachmentName)
    )

    fun reviewRequest(requestId: String, approve: Boolean, actorId: String, note: String = "") =
        dispatch(actorId, AttendanceCommand.ReviewRequest(requestId, approve, note))

    fun updateBranchGeofence(branchId: String, newRadiusMeters: Double, actorId: String) =
        dispatch(actorId, AttendanceCommand.UpdateGeofence(branchId, newRadiusMeters))

    fun addBranch(name: String, city: String, lat: Double, lng: Double, radiusMeters: Double, actorId: String) =
        dispatch(actorId, AttendanceCommand.AddBranch(name, city, lat, lng, radiusMeters))

    fun resetBoundDevice(employeeId: String, actorId: String) =
        dispatch(actorId, AttendanceCommand.ResetDevice(employeeId))

    fun manualOverrideAttendance(employeeId: String, status: AttendanceStatus, overtimeMinutes: Int, reason: String, actorId: String) =
        dispatch(actorId, AttendanceCommand.ManualOverride(employeeId, status, overtimeMinutes, reason))

    fun assignFieldTask(employeeId: String, title: String, clientName: String, locationName: String, actorId: String) =
        dispatch(actorId, AttendanceCommand.AssignFieldTask(employeeId, title, clientName, locationName))

    fun advanceFieldTaskStatus(taskId: String, actorId: String, note: String = "") =
        dispatch(actorId, AttendanceCommand.AdvanceFieldTask(taskId, note))

    fun addSalafaAdvance(employeeId: String, totalAmount: Double, monthlyInstallment: Double, reason: String, actorId: String) =
        dispatch(actorId, AttendanceCommand.AddSalafa(employeeId, totalAmount, monthlyInstallment, reason))

    /** Returns the new letter (found by its derived id) or null on failure. */
    fun issueHrLetter(employeeId: String, type: HrLetterType, summary: String, actorId: String): HrLetter? {
        val before = _state.value.hrLetters.map { it.id }.toSet()
        val (ok, _) = dispatch(actorId, AttendanceCommand.IssueHrLetter(employeeId, type, summary))
        return if (ok) _state.value.hrLetters.firstOrNull { it.id !in before } else null
    }

    fun addCompanyAsset(employeeId: String, assetTag: String, category: AssetCategory, modelName: String, actorId: String) =
        dispatch(actorId, AttendanceCommand.AddAsset(employeeId, assetTag, category, modelName))

    fun broadcastNotice(title: String, body: String, targetBranchId: String?, channels: Set<NotificationChannel>, actorId: String) =
        dispatch(actorId, AttendanceCommand.BroadcastNotice(title, body, targetBranchId, channels))

    // ---------------------------------------------------------------- people & shift management

    fun createEmployee(profile: EmployeeProfile, pin: String, actorId: String) =
        dispatch(actorId, AttendanceCommand.CreateEmployee(profile, pin))

    fun updateEmployee(employeeId: String, profile: EmployeeProfile, actorId: String) =
        dispatch(actorId, AttendanceCommand.UpdateEmployee(employeeId, profile))

    fun setEmployeePin(employeeId: String, pin: String, actorId: String) =
        dispatch(actorId, AttendanceCommand.SetEmployeePin(employeeId, pin))

    fun setEmployeeActive(employeeId: String, active: Boolean, actorId: String) =
        dispatch(actorId, AttendanceCommand.SetEmployeeActive(employeeId, active))

    fun upsertShift(shift: Shift, actorId: String) =
        dispatch(actorId, AttendanceCommand.UpsertShift(shift))

    fun deleteShift(shiftId: String, actorId: String) =
        dispatch(actorId, AttendanceCommand.DeleteShift(shiftId))

    fun updateBranch(branch: com.company.attendants.domain.model.Branch, actorId: String) =
        dispatch(actorId, AttendanceCommand.UpdateBranch(branch))

    fun deleteBranch(branchId: String, actorId: String) =
        dispatch(actorId, AttendanceCommand.DeleteBranch(branchId))

    /** Real GPS fix of this phone, or null if location is unavailable / permission denied. */
    suspend fun currentLocation(): com.company.attendants.core.platform.LocationFix? =
        platformBridge.captureCurrentLocation(0.0, 0.0).takeUnless { it.isSimulatedFallback }

    fun updateCompanyName(name: String, actorId: String) =
        dispatch(actorId, AttendanceCommand.UpdateCompanyName(name))

    // ---------------------------------------------------------------- read-only computations

    fun computeDocumentAlerts(): List<DocumentExpiryAlert> {
        val snap = _state.value
        return snap.documents
            .map { AttendanceAndPayrollEngine.evaluateDocumentExpiry(it, snap.today) }
            .sortedBy { it.daysRemaining }
    }

    fun computeAllPayrollSlips(): List<PayrollSlip> =
        _state.value.employees.filter { it.active }.mapNotNull { computeEmployeePayrollSlip(it.id) }

    fun computeEmployeePayrollSlip(employeeId: String): PayrollSlip? {
        val snap = _state.value
        val emp = snap.employees.firstOrNull { it.id == employeeId } ?: return null
        val shift = snap.shifts.firstOrNull { it.id == emp.shiftId } ?: snap.shifts.firstOrNull() ?: return null
        val today = snap.today
        val monthStart = LocalDate(today.year, today.month, 1)
        val monthEnd = monthStart.plus(DatePeriod(months = 1)).minus(DatePeriod(days = 1))
        // Only this month's attendance counts for this month's pay.
        val monthRecords = snap.attendanceRecords.filter { it.employeeId == employeeId && it.date >= monthStart && it.date <= monthEnd }
        fun workingDaysBetween(from: LocalDate, to: LocalDate): Int {
            var n = 0
            var d = from
            while (d <= to) {
                if (d.dayOfWeek !in shift.weeklyOffDays) n++
                d = d.plus(DatePeriod(days = 1))
            }
            return n
        }
        val workingDays = workingDaysBetween(monthStart, monthEnd).coerceAtLeast(1)
        // Absences can only be counted for days that have passed (from joining date, up to yesterday;
        // today only if the employee already has a record).
        val countFrom = maxOf(monthStart, emp.joiningDate)
        val countTo = if (monthRecords.any { it.date == today }) today else today.minus(DatePeriod(days = 1))
        val elapsed = if (countTo < countFrom) 0 else workingDaysBetween(countFrom, countTo)
        val approvedExpenses = snap.requests
            .filter { it.employeeId == employeeId && it.type == RequestType.EXPENSE_CLAIM && it.status == RequestStatus.APPROVED }
            .sumOf { it.amount ?: 0.0 }
        val activeSalafas = snap.advances.filter { it.employeeId == employeeId && it.active }
        return AttendanceAndPayrollEngine.calculatePayrollSlip(
            employee = emp,
            shift = shift,
            monthLabel = snap.activeMonthLabel,
            workingDays = workingDays,
            records = monthRecords,
            approvedExpenses = approvedExpenses,
            bonus = 0.0,
            activeSalafas = activeSalafas,
            elapsedWorkingDays = elapsed
        )
    }

    fun calculateEosb(employeeId: String, yearsOfService: Double, isResignation: Boolean): EosbResult? {
        val emp = _state.value.employees.firstOrNull { it.id == employeeId } ?: return null
        return AttendanceAndPayrollEngine.calculateEndOfServiceBenefit(
            monthlyGrossSalary = emp.salaryStructure.grossMonthlySalary,
            yearsOfService = yearsOfService,
            isResignation = isResignation
        )
    }

    // ---------------------------------------------------------------- exports

    fun exportWpsCsv(actorId: String): ExportResult {
        val slips = computeAllPayrollSlips()
        val csv = AttendanceAndPayrollEngine.generateWpsCsvReport(slips, _state.value.companyName)
        val result = platformBridge.exportAndShareTextFile(
            fileName = "WPS_Payroll_${_state.value.activeMonthLabel.replace(" ", "_")}.csv",
            content = csv,
            mimeType = "text/csv"
        )
        dispatch(actorId, AttendanceCommand.RecordAudit("WPS_CSV_EXPORTED", "${slips.size} employees", result.message))
        return result
    }

    fun exportEmployeePayslipPdf(employeeId: String): ExportResult {
        val emp = _state.value.employees.firstOrNull { it.id == employeeId }
            ?: return ExportResult(false, "", "Employee not found")
        val slip = computeEmployeePayrollSlip(employeeId)
            ?: return ExportResult(false, "", "Payslip unavailable")
        val text = AttendanceAndPayrollEngine.generatePayslipDocumentText(slip, emp, _state.value.companyName)
        return platformBridge.exportAndSharePdf(
            fileName = "Payslip_${emp.employeeCode}_${slip.monthLabel.replace(" ", "_")}.pdf",
            title = "${_state.value.companyName} — Digital Payslip",
            lines = text.lines()
        )
    }

    fun exportHrLetterPdf(letter: HrLetter): ExportResult {
        val emp = _state.value.employees.firstOrNull { it.id == letter.employeeId }
            ?: return ExportResult(false, "", "Employee not found")
        val lines = listOf(
            "Reference No : ${letter.referenceNo}",
            "Issue Date   : ${letter.issuedDate}",
            "Letter Type  : ${letter.type.name.replace('_', ' ')}",
            "----------------------------------------------",
            "Employee     : ${emp.fullName} (${emp.employeeCode})",
            "Designation  : ${emp.designation} — ${emp.department}",
            "Joining Date : ${emp.joiningDate}",
            "Gross Salary : ${emp.salaryStructure.grossMonthlySalary} ${emp.salaryStructure.currency.code}",
            "----------------------------------------------",
            "Details:",
            letter.summary,
            "",
            "Authorized By: ${letter.issuedBy}",
            _state.value.companyName
        )
        return platformBridge.exportAndSharePdf(
            fileName = "${letter.type.name}_${emp.employeeCode}.pdf",
            title = "${_state.value.companyName} — Official HR Document",
            lines = lines
        )
    }

    private companion object {
        const val MAX_SYNC_BATCH = 50

        // In a companion so it exists before instance fields (the queue is loaded during construction).
        val queueSerializer = ListSerializer(CommandEnvelope.serializer())
    }
}
