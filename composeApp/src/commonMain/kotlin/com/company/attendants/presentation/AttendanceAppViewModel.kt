package com.company.attendants.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.company.attendants.core.platform.providePlatformBridge
import com.company.attendants.core.storage.KeyValueStore
import com.company.attendants.core.storage.StorageKeys
import com.company.attendants.core.storage.provideKeyValueStore
import com.company.attendants.data.repository.AttendanceRepository
import com.company.attendants.data.repository.AttendanceStateSnapshot
import com.company.attendants.data.repository.SyncStatus
import com.company.attendants.domain.engine.EosbResult
import com.company.attendants.domain.model.AppLanguage
import com.company.attendants.domain.model.AssetCategory
import com.company.attendants.domain.model.AttendanceStatus
import com.company.attendants.domain.model.DocumentExpiryAlert
import com.company.attendants.domain.model.Employee
import com.company.attendants.domain.model.HrLetter
import com.company.attendants.domain.model.HrLetterType
import com.company.attendants.domain.model.NotificationChannel
import com.company.attendants.domain.model.PayrollSlip
import com.company.attendants.domain.model.RequestType
import com.company.attendants.domain.model.Shift
import com.company.attendants.domain.model.VerificationMethod
import com.company.attendants.sync.EmployeeProfile
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

enum class WorkspaceMode {
    EMPLOYEE,
    ADMIN
}

enum class EmployeeTab {
    HOME,
    CALENDAR,
    REQUESTS,
    PAYSLIP
}

/** HR / admin bottom tabs. Specialist tools open from MORE (see [AdminTool]). */
enum class AdminTab {
    DASHBOARD,
    APPROVALS,
    TEAM,
    MORE
}

/** Full-screen tools opened from the dashboard or the "More" menu. */
enum class AdminTool {
    LIVE_ATTENDANCE,
    BRANCH_FIELD,
    PAYROLL,
    HR_DOCUMENTS,
    FACE_REVIEW,
    SETTINGS
}

/** Shortcut into the Team tab (e.g. dashboard "Add employee" opens the editor directly). */
enum class TeamLaunch {
    ADD_EMPLOYEE,
    IMPORT_CSV,
    ADD_BRANCH,
    ADD_SHIFT
}

/** Which door the user signed in through: the company panel, or an employee's own screens. */
enum class Portal { MANAGEMENT, EMPLOYEE }

enum class FaceCaptureMode {
    OFFICE,
    FIELD,
    /** Leaving: same face check as check-in. */
    CHECK_OUT,
    /** Going on a break (meal, prayer...) / coming back: face check both ways. */
    BREAK_START,
    BREAK_END,
    /** HR takes an employee's reference face photo. */
    ENROLL
}

data class AppUiState(
    val language: AppLanguage = AppLanguage.BANGLA,
    val darkMode: Boolean = false,
    val loggedInEmployeeId: String? = null,
    val workspaceMode: WorkspaceMode = WorkspaceMode.EMPLOYEE,
    val employeeTab: EmployeeTab = EmployeeTab.HOME,
    val adminTab: AdminTab = AdminTab.DASHBOARD,
    val adminTool: AdminTool? = null,
    /** "Back" from a tool returns to the dashboard when it was opened there. */
    val adminToolFromDashboard: Boolean = false,
    val teamLaunch: TeamLaunch? = null,
    /** Non-null while the face camera is open for a check-in. */
    val faceCapture: FaceCaptureMode? = null,
    /** Employee whose reference photo HR is taking (with [FaceCaptureMode.ENROLL]). */
    val faceEnrollFor: String? = null,
    /** "Matching your face…" (waiting for the server) or "checking the photo…" (HR). */
    val faceBusy: Boolean = false,
    val checkInBusy: Boolean = false,
    val bannerMessage: String? = null,
    val bannerIsError: Boolean = false,
    val lastEosbResult: EosbResult? = null,
    val isLoggingIn: Boolean = false
)

class AttendanceAppViewModel(
    private val store: KeyValueStore = provideKeyValueStore(),
    val repository: AttendanceRepository = AttendanceRepository(providePlatformBridge(), store)
) : ViewModel() {

    val data: StateFlow<AttendanceStateSnapshot> = repository.state
    val syncStatus: StateFlow<SyncStatus> = repository.syncStatus

    private val _uiState = MutableStateFlow(restoreUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private var autoSyncJob: Job? = null

    val deviceId: String
        get() = repository.currentDeviceId

    init {
        if (_uiState.value.loggedInEmployeeId != null) startAutoSync()
    }

    /** Restores language, theme and the signed-in session saved on the previous launch. */
    private fun restoreUiState(): AppUiState {
        val language = store.getString(StorageKeys.LANGUAGE)
            ?.let { code -> AppLanguage.entries.firstOrNull { it.code == code } }
            ?: AppLanguage.BANGLA
        val dark = store.getString(StorageKeys.DARK_MODE) == "true"
        val sessionEmp = store.getString(StorageKeys.SESSION_EMPLOYEE_ID)
            ?.let { id -> repository.state.value.employees.firstOrNull { it.id == id } }
        val portal = store.getString(StorageKeys.SESSION_PORTAL)?.let { p -> Portal.entries.firstOrNull { it.name == p } }
        val management = portal == Portal.MANAGEMENT && sessionEmp?.role?.hasAdminAccess == true
        return AppUiState(
            language = language,
            darkMode = dark,
            loggedInEmployeeId = sessionEmp?.id,
            workspaceMode = if (management) WorkspaceMode.ADMIN else WorkspaceMode.EMPLOYEE
        )
    }

    fun setLanguage(language: AppLanguage) {
        store.putString(StorageKeys.LANGUAGE, language.code)
        _uiState.update { it.copy(language = language) }
    }

    fun toggleDarkMode() {
        _uiState.update { it.copy(darkMode = !it.darkMode) }
        store.putString(StorageKeys.DARK_MODE, _uiState.value.darkMode.toString())
    }

    /** Admin action (demo mode): wipe saved data and restore the demo company. */
    fun resetDemoData() {
        if (repository.isServerMode) {
            showBanner("Reset is only available in demo mode. Server data is managed on the server.", isError = true)
            return
        }
        repository.resetToDemoData()
        store.remove(StorageKeys.SESSION_EMPLOYEE_ID)
        _uiState.update { it.copy(loggedInEmployeeId = null, bannerMessage = "Demo data restored.", bannerIsError = false) }
    }

    override fun onCleared() {
        repository.persist()
        super.onCleared()
    }

    fun clearBanner() {
        _uiState.update { it.copy(bannerMessage = null, bannerIsError = false) }
    }

    private fun showBanner(message: String, isError: Boolean = false) {
        _uiState.update { it.copy(bannerMessage = message, bannerIsError = isError) }
    }

    /** Shows the result of a local action and, in server mode, pushes it right away. */
    private fun report(result: Pair<Boolean, String>) {
        val (ok, msg) = result
        showBanner(msg, isError = !ok)
        if (repository.isServerMode && repository.hasPendingCommands) syncInBackground(silent = true)
    }

    // ------------------------------------------------------------------ server & sync

    /** Server address entered on the login screen; blank = demo mode on this device only. */
    fun setServerUrl(url: String): Boolean {
        com.company.attendants.sync.ServerUrlRules.check(url)?.let {
            showBanner(it, isError = true)
            return false
        }
        if (repository.hasPendingCommands && url.trim().trimEnd('/') != repository.syncStatus.value.serverUrl) {
            showBanner("Unsynced changes exist — sync them before changing server.", isError = true)
            return false
        }
        repository.configureServer(url)
        return true
    }

    fun syncNow() = syncInBackground(silent = false)

    /** silent = only surface problems the user must know about (rejections, expired session). */
    private fun syncInBackground(silent: Boolean) {
        viewModelScope.launch {
            val report = repository.syncNow()
            if (report.sessionExpired && _uiState.value.loggedInEmployeeId != null) {
                endSession()
                showBanner("Session expired. Please sign in again.", isError = true)
            } else if (!silent || report.message.startsWith("Server rejected")) {
                showBanner(report.message, isError = !report.ok)
            }
        }
    }

    private fun startAutoSync() {
        if (!repository.isServerMode) return
        autoSyncJob?.cancel()
        autoSyncJob = viewModelScope.launch {
            while (isActive) {
                val report = repository.syncNow()
                if (report.sessionExpired) {
                    endSession()
                    showBanner("Session expired. Please sign in again.", isError = true)
                    break
                }
                delay(AUTO_SYNC_INTERVAL_MS)
            }
        }
    }

    // ------------------------------------------------------------------ auth

    /** Sign-in through the chosen door. Management needs an owner / HR / manager account. */
    fun loginWithCredentials(portal: Portal, identifier: String, pin: String) {
        if (identifier.isBlank() || pin.isBlank()) {
            showBanner("Enter your employee code and PIN.", isError = true)
            return
        }
        if (repository.isServerMode) {
            _uiState.update { it.copy(isLoggingIn = true) }
            viewModelScope.launch {
                runCatching { repository.serverLogin(identifier, pin) }
                    .onSuccess { emp ->
                        if (portal == Portal.MANAGEMENT && !emp.role.hasAdminAccess) {
                            repository.serverLogout()
                            showBanner(MSG_NOT_MANAGEMENT, isError = true)
                        } else startSession(emp, portal)
                    }
                    .onFailure { showBanner(it.message ?: "Sign-in failed", isError = true) }
                _uiState.update { it.copy(isLoggingIn = false) }
            }
            return
        }
        val emp = repository.findEmployeeByCredentials(identifier, pin)
        if (emp == null) {
            // Fresh phone without a server: nothing to sign in to yet — point to "New company".
            showBanner(
                if (portal == Portal.MANAGEMENT && !repository.hasLocalCompany) MSG_NO_LOCAL_COMPANY
                else "Invalid credentials or PIN.",
                isError = true
            )
            return
        }
        if (portal == Portal.MANAGEMENT && !emp.role.hasAdminAccess) {
            showBanner(MSG_NOT_MANAGEMENT, isError = true)
            return
        }
        loginEmployee(emp, portal)
    }

    /** Management "create company": on the server (first start, with its setup code) or on this phone. */
    fun signUpCompany(form: com.company.attendants.feature.auth.CompanySignup) {
        val setup = com.company.attendants.sync.CompanySetup(
            companyName = form.companyName,
            adminCode = form.adminCode.uppercase(),
            adminName = form.adminName,
            adminPin = form.pin,
            currency = form.currency
        )
        if (repository.isServerMode) {
            _uiState.update { it.copy(isLoggingIn = true) }
            viewModelScope.launch {
                runCatching { repository.serverSignup(setup, form.setupCode) }
                    .onSuccess { emp -> startSession(emp, Portal.MANAGEMENT, "Company created. Welcome!") }
                    .onFailure { showBanner(it.message ?: "Sign-up failed", isError = true) }
                _uiState.update { it.copy(isLoggingIn = false) }
            }
            return
        }
        if (repository.hasLocalCompany) {
            showBanner(MSG_LOCAL_COMPANY_EXISTS, isError = true)
            return
        }
        val admin = repository.createLocalCompany(setup)
        repository.bindDeviceIfNeeded(admin.id)
        startSession(admin, Portal.MANAGEMENT, "Company created. Welcome!")
    }

    private fun loginEmployee(emp: Employee, portal: Portal) {
        val (deviceOk, boundId) = repository.bindDeviceIfNeeded(emp.id)
        if (!deviceOk) {
            showBanner(
                "Proxy Blocked: Account locked to device $boundId. Ask Admin to reset device.",
                isError = true
            )
            return
        }
        startSession(emp, portal)
    }

    private fun startSession(emp: Employee, portal: Portal, welcome: String? = null) {
        store.putString(StorageKeys.SESSION_EMPLOYEE_ID, emp.id)
        store.putString(StorageKeys.SESSION_PORTAL, portal.name)
        val management = portal == Portal.MANAGEMENT && emp.role.hasAdminAccess
        _uiState.update {
            it.copy(
                loggedInEmployeeId = emp.id,
                workspaceMode = if (management) WorkspaceMode.ADMIN else WorkspaceMode.EMPLOYEE,
                employeeTab = EmployeeTab.HOME,
                adminTab = AdminTab.DASHBOARD,
                adminTool = null,
                bannerMessage = welcome ?: "Signed in as ${emp.fullName} (${emp.role.name})",
                bannerIsError = false
            )
        }
        startAutoSync()
    }

    private fun endSession() {
        autoSyncJob?.cancel()
        store.remove(StorageKeys.SESSION_EMPLOYEE_ID)
        store.remove(StorageKeys.SESSION_PORTAL)
        _uiState.update { it.copy(loggedInEmployeeId = null) }
    }

    fun logout() {
        if (!repository.isServerMode) {
            endSession()
            clearBanner()
            return
        }
        viewModelScope.launch {
            if (repository.hasPendingCommands) repository.syncNow()
            if (!repository.serverLogout()) {
                showBanner("You have changes not yet synced. Connect to the internet and sync before signing out.", isError = true)
                return@launch
            }
            endSession()
            clearBanner()
        }
    }

    fun toggleWorkspaceMode() {
        val emp = currentEmployee() ?: return
        if (!emp.role.hasAdminAccess) return
        _uiState.update {
            val next = if (it.workspaceMode == WorkspaceMode.ADMIN) WorkspaceMode.EMPLOYEE else WorkspaceMode.ADMIN
            it.copy(workspaceMode = next)
        }
    }

    fun selectEmployeeTab(tab: EmployeeTab) {
        _uiState.update { it.copy(employeeTab = tab) }
    }

    fun selectAdminTab(tab: AdminTab) {
        _uiState.update { it.copy(adminTab = tab, adminTool = null) }
    }

    fun openAdminTool(tool: AdminTool, fromDashboard: Boolean = false) {
        _uiState.update { it.copy(adminTab = AdminTab.MORE, adminTool = tool, adminToolFromDashboard = fromDashboard) }
    }

    fun closeAdminTool() {
        _uiState.update {
            it.copy(
                adminTool = null,
                adminTab = if (it.adminToolFromDashboard) AdminTab.DASHBOARD else it.adminTab,
                adminToolFromDashboard = false
            )
        }
    }

    fun openTeam(launch: TeamLaunch? = null) {
        _uiState.update { it.copy(adminTab = AdminTab.TEAM, adminTool = null, teamLaunch = launch) }
    }

    /** The Team tab reads the shortcut once. */
    fun consumeTeamLaunch(): TeamLaunch? {
        val launch = _uiState.value.teamLaunch
        if (launch != null) _uiState.update { it.copy(teamLaunch = null) }
        return launch
    }

    // ------------------------------------------------------------------ face verification

    /** Check-in entry point: opens the face camera when the company requires it, else device biometrics. */
    fun startCheckIn(field: Boolean = false) {
        if (_uiState.value.checkInBusy) return
        val snap = data.value
        // The server compares every check-in photo with the HR photo: without one, check-in can't work.
        if (snap.faceVerificationRequired && snap.serverFaceMatching && currentEmployee()?.facePhotoId == null) {
            showBanner(MSG_NO_FACE_PHOTO, isError = true)
            return
        }
        if (snap.faceVerificationRequired && repository.supportsFaceCapture) {
            _uiState.update { it.copy(faceCapture = if (field) FaceCaptureMode.FIELD else FaceCaptureMode.OFFICE) }
        } else {
            checkInWithBiometrics(isFieldRemote = field, note = if (field) "Field visit" else "")
        }
    }

    fun cancelFaceCapture() {
        _uiState.update { it.copy(faceCapture = null, faceEnrollFor = null) }
    }

    fun faceCaptureFailed(message: String) {
        _uiState.update { it.copy(faceCapture = null, faceEnrollFor = null) }
        showBanner(message, isError = true)
    }

    /** Called with the cropped photo after the blink check passed. */
    fun onFaceCaptured(jpeg: ByteArray) {
        val mode = _uiState.value.faceCapture ?: return
        if (mode == FaceCaptureMode.ENROLL) {
            val target = _uiState.value.faceEnrollFor
            _uiState.update { it.copy(faceCapture = null, faceEnrollFor = null) }
            if (target != null) submitFaceEnrollment(target, jpeg)
            return
        }
        val emp = currentEmployee() ?: return
        _uiState.update { it.copy(faceCapture = null, checkInBusy = true) }
        viewModelScope.launch {
            // Anti-proxy: match the live photo with the HR photo first. No match = no attendance.
            if (data.value.serverFaceMatching && data.value.faceVerificationRequired) {
                _uiState.update { it.copy(faceBusy = true) }
                val verdict = repository.verifyFaceOnline(jpeg)
                _uiState.update { it.copy(faceBusy = false) }
                // null = no internet: the check-in is saved and the server matches it at sync.
                if (verdict != null && verdict.enabled && !verdict.match) {
                    showBanner(verdict.message, isError = true)
                    _uiState.update { it.copy(checkInBusy = false) }
                    return@launch
                }
            }
            val photoId = repository.saveSelfie(jpeg)
            if (mode == FaceCaptureMode.CHECK_OUT || mode == FaceCaptureMode.BREAK_START || mode == FaceCaptureMode.BREAK_END) {
                report(
                    if (mode == FaceCaptureMode.CHECK_OUT) repository.checkOut(emp.id, selfiePhotoId = photoId, livenessPassed = true)
                    else repository.toggleBreak(emp.id, selfiePhotoId = photoId, livenessPassed = true)
                )
                _uiState.update { it.copy(checkInBusy = false) }
                return@launch
            }
            report(
                repository.checkIn(
                    employeeId = emp.id,
                    actorId = emp.id,
                    verificationMethod = VerificationMethod.LIVE_SELFIE,
                    isFieldRemote = mode == FaceCaptureMode.FIELD,
                    note = if (mode == FaceCaptureMode.FIELD) "Field visit" else "",
                    selfiePhotoId = photoId,
                    livenessPassed = true
                )
            )
            _uiState.update { it.copy(checkInBusy = false) }
        }
    }

    /** HR: open the camera to take [employeeId]'s face photo. */
    fun startFaceEnroll(employeeId: String) {
        if (!repository.supportsFaceCapture) {
            showBanner("Camera unavailable on this device.", isError = true)
            return
        }
        _uiState.update { it.copy(faceCapture = FaceCaptureMode.ENROLL, faceEnrollFor = employeeId) }
    }

    val supportsFacePhotoPick: Boolean get() = repository.supportsImagePick

    /** HR: pick the employee's face photo from the gallery. */
    fun enrollFaceFromGallery(employeeId: String) {
        viewModelScope.launch {
            val jpeg = repository.pickFacePhoto() ?: return@launch
            submitFaceEnrollment(employeeId, jpeg)
        }
    }

    /** Checks the photo on the server (one clear face) and saves it as the employee's face photo. */
    private fun submitFaceEnrollment(employeeId: String, jpeg: ByteArray) {
        viewModelScope.launch {
            _uiState.update { it.copy(faceBusy = true) }
            val check = repository.checkFacePhotoOnline(jpeg)
            _uiState.update { it.copy(faceBusy = false) }
            if (check != null && check.enabled && !check.ok) {
                showBanner(check.message, isError = true)
                return@launch
            }
            report(repository.enrollFace(employeeId, jpeg, actorId))
        }
    }

    fun reviewFace(recordId: String, approved: Boolean) = report(repository.reviewFace(recordId, approved, actorId))

    fun resetFace(employeeId: String) = report(repository.resetFace(employeeId, actorId))

    fun setBreakFaceVerification(required: Boolean) = report(repository.setBreakFaceVerification(required, actorId))

    fun setFaceVerification(required: Boolean) = report(repository.setFaceVerification(required, actorId))

    /** Selfie / reference photo bytes (from the phone, or downloaded for HR). */
    suspend fun loadPhoto(id: String): ByteArray? = repository.loadPhoto(id)

    fun currentEmployee(): Employee? {
        val id = _uiState.value.loggedInEmployeeId ?: return null
        return data.value.employees.firstOrNull { it.id == id }
    }

    private val actorId: String get() = _uiState.value.loggedInEmployeeId.orEmpty()

    // ------------------------------------------------------------------ employee actions

    fun toggleOfflineMode(enabled: Boolean) {
        repository.toggleOfflineMode(enabled)
        showBanner(if (enabled) "Offline mode active — punches will queue locally." else "Online mode active.")
        if (!enabled && repository.isServerMode) syncInBackground(silent = true)
    }

    fun syncOfflinePunches() {
        if (repository.isServerMode) {
            repository.toggleOfflineMode(false)
            syncNow()
            return
        }
        val count = repository.syncPendingRecords(actorId)
        showBanner(if (count > 0) "Synced $count offline punch record(s)." else "All records are already synced.")
    }

    fun checkInWithBiometrics(isFieldRemote: Boolean = false, simulateMockGps: Boolean = false, note: String = "") {
        val emp = currentEmployee() ?: return
        viewModelScope.launch {
            val auth = repository.performBiometricAuth(
                title = "Mawjood Attendance Verification",
                subtitle = if (isFieldRemote) "Verify identity for Field GPS Check-In" else "Verify identity for Office Check-In"
            )
            if (!auth.success) {
                showBanner("Biometric verification failed: ${auth.message}", isError = true)
                return@launch
            }
            report(
                repository.checkIn(
                    employeeId = emp.id,
                    actorId = emp.id,
                    verificationMethod = if (isFieldRemote) VerificationMethod.FIELD_GPS else auth.method,
                    isFieldRemote = isFieldRemote,
                    simulateMockGps = simulateMockGps,
                    note = note
                )
            )
        }
    }

    /** Leaving: the same face check as check-in (camera + blink + match with the HR photo). */
    fun checkOut() = faceGate(
        mode = FaceCaptureMode.CHECK_OUT,
        subtitle = "Verify identity to check out",
        noFaceRule = { repository.checkOut(it) },
        deviceBiometric = { id, method -> repository.checkOut(id, verificationMethod = method) }
    )

    /** Starting or ending a break (meal, prayer...): face check both ways, only if HR turned it on. */
    fun toggleBreak() {
        val emp = currentEmployee() ?: return
        if (!data.value.breakFaceVerificationRequired) {
            report(repository.toggleBreak(emp.id))
            return
        }
        val today = data.value.attendanceRecords.firstOrNull { it.employeeId == emp.id && it.date == data.value.today }
        val onBreak = today?.breaks?.lastOrNull()?.let { it.endMinute == null } == true
        faceGate(
            mode = if (onBreak) FaceCaptureMode.BREAK_END else FaceCaptureMode.BREAK_START,
            subtitle = if (onBreak) "Verify identity to end the break" else "Verify identity to start a break",
            noFaceRule = { repository.toggleBreak(it) },
            deviceBiometric = { id, method -> repository.toggleBreak(id, verificationMethod = method) }
        )
    }

    /** Opens the face camera for [mode] (or device Face ID / no check, depending on company rules and phone). */
    private fun faceGate(
        mode: FaceCaptureMode,
        subtitle: String,
        noFaceRule: (String) -> Pair<Boolean, String>,
        deviceBiometric: (String, VerificationMethod) -> Pair<Boolean, String>
    ) {
        if (_uiState.value.checkInBusy) return
        val emp = currentEmployee() ?: return
        val snap = data.value
        if (!snap.faceVerificationRequired) {
            report(noFaceRule(emp.id))
            return
        }
        if (snap.serverFaceMatching && emp.facePhotoId == null) {
            showBanner(MSG_NO_FACE_PHOTO, isError = true)
            return
        }
        if (repository.supportsFaceCapture) {
            _uiState.update { it.copy(faceCapture = mode) }
            return
        }
        // No in-app camera (iPhone): device Face ID.
        viewModelScope.launch {
            val auth = repository.performBiometricAuth("Mawjood Attendance Verification", subtitle)
            if (!auth.success) {
                showBanner("Biometric verification failed: ${auth.message}", isError = true)
                return@launch
            }
            report(deviceBiometric(emp.id, auth.method))
        }
    }

    fun submitRequest(
        type: RequestType,
        title: String,
        reason: String,
        startDate: LocalDate,
        endDate: LocalDate,
        hours: Double? = null,
        amount: Double? = null
    ) {
        val emp = currentEmployee() ?: return
        report(repository.submitRequest(emp.id, type, title, reason, startDate, endDate, hours, amount))
    }

    // ------------------------------------------------------------------ admin actions

    fun reviewRequest(requestId: String, approve: Boolean, note: String = "") =
        report(repository.reviewRequest(requestId, approve, actorId, note))

    fun updateBranchGeofence(branchId: String, radiusMeters: Double) =
        report(repository.updateBranchGeofence(branchId, radiusMeters, actorId))

    fun addBranch(name: String, city: String, lat: Double, lng: Double, radius: Double) =
        report(repository.addBranch(name, city, lat, lng, radius, actorId))

    fun resetEmployeeDevice(employeeId: String) =
        report(repository.resetBoundDevice(employeeId, actorId))

    fun manualOverride(employeeId: String, status: AttendanceStatus, overtimeMins: Int, reason: String) =
        report(repository.manualOverrideAttendance(employeeId, status, overtimeMins, reason, actorId))

    fun assignFieldTask(employeeId: String, title: String, clientName: String, location: String) =
        report(repository.assignFieldTask(employeeId, title, clientName, location, actorId))

    fun advanceTaskStatus(taskId: String) =
        report(repository.advanceFieldTaskStatus(taskId, actorId))

    fun addSalafa(employeeId: String, totalAmount: Double, monthlyInstallment: Double, reason: String) =
        report(repository.addSalafaAdvance(employeeId, totalAmount, monthlyInstallment, reason, actorId))

    fun issueHrLetter(employeeId: String, type: HrLetterType, summary: String) {
        val letter = repository.issueHrLetter(employeeId, type, summary, actorId)
        report(
            if (letter != null) true to "${type.name.replace('_', ' ')} issued (${letter.referenceNo})."
            else false to "Could not issue letter."
        )
    }

    fun exportLetterPdf(letter: HrLetter) {
        val res = repository.exportHrLetterPdf(letter)
        showBanner(res.message, isError = !res.success)
    }

    fun addAsset(employeeId: String, tag: String, category: AssetCategory, model: String) =
        report(repository.addCompanyAsset(employeeId, tag, category, model, actorId))

    fun broadcastNotice(title: String, body: String, channels: Set<NotificationChannel>) =
        report(repository.broadcastNotice(title, body, null, channels, actorId))

    fun exportWpsCsv() {
        val res = repository.exportWpsCsv(actorId)
        showBanner(res.message, isError = !res.success)
    }

    fun exportPayslipPdf(employeeId: String) {
        val res = repository.exportEmployeePayslipPdf(employeeId)
        showBanner(res.message, isError = !res.success)
    }

    fun calculateEosb(employeeId: String, years: Double, isResignation: Boolean) {
        val res = repository.calculateEosb(employeeId, years, isResignation)
        _uiState.update { it.copy(lastEosbResult = res) }
    }

    // ------------------------------------------------------------------ people & shift management

    /** Returns true when saved, so the editor can close. */
    fun saveEmployee(employeeId: String?, profile: EmployeeProfile, newPin: String): Boolean {
        val result = if (employeeId == null) {
            repository.createEmployee(profile, newPin.trim(), actorId)
        } else {
            val saved = repository.updateEmployee(employeeId, profile, actorId)
            if (saved.first && newPin.isNotBlank()) repository.setEmployeePin(employeeId, newPin.trim(), actorId) else saved
        }
        report(result)
        return result.first
    }

    fun setEmployeeActive(employeeId: String, active: Boolean) =
        report(repository.setEmployeeActive(employeeId, active, actorId))

    fun saveShift(shift: Shift): Boolean {
        val result = repository.upsertShift(shift, actorId)
        report(result)
        return result.first
    }

    /**
     * Work hours typed by HR for an employee: reuses a shift with exactly these hours, or creates one
     * (weekly off, grace and overtime copied from the company's first shift). Returns its id, or null.
     */
    fun shiftForHours(startMinute: Int, endMinute: Int): String? {
        val snap = data.value
        snap.shifts.firstOrNull {
            it.type == com.company.attendants.domain.model.ShiftType.FIXED && it.startMinute == startMinute && it.endMinute == endMinute
        }?.let { return it.id }
        val length = com.company.attendants.sync.ManagementRules.shiftLength(startMinute, endMinute)
        if (length < 60) {
            showBanner("Work hours must be at least 1 hour.", isError = true)
            return null
        }
        val template = snap.shifts.firstOrNull()
        val name = com.company.attendants.sync.ManagementRules.formatClock(startMinute) + "–" +
            com.company.attendants.sync.ManagementRules.formatClock(endMinute)
        val shift = Shift(
            id = "",
            name = name,
            type = com.company.attendants.domain.model.ShiftType.FIXED,
            startMinute = startMinute,
            endMinute = endMinute,
            gracePeriodMinutes = template?.gracePeriodMinutes ?: 15,
            requiredDailyMinutes = length,
            overtimeThresholdMinutes = template?.overtimeThresholdMinutes ?: 30,
            regularOvertimeMultiplier = template?.regularOvertimeMultiplier ?: 1.5,
            holidayOvertimeMultiplier = template?.holidayOvertimeMultiplier ?: 2.0,
            weeklyOffDays = template?.weeklyOffDays ?: setOf(kotlinx.datetime.DayOfWeek.FRIDAY)
        )
        val result = repository.upsertShift(shift, actorId)
        if (!result.first) {
            showBanner(result.second, isError = true)
            return null
        }
        return data.value.shifts.lastOrNull { it.startMinute == startMinute && it.endMinute == endMinute && it.name == name }?.id
    }

    fun deleteShift(shiftId: String) = report(repository.deleteShift(shiftId, actorId))

    fun updateCompanyName(name: String) = report(repository.updateCompanyName(name, actorId))

    /** Creates (existing == null) or updates a branch. Returns true when saved. */
    fun saveBranch(
        existing: com.company.attendants.domain.model.Branch?,
        name: String,
        city: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Double,
        wifiSsid: String,
        qrToken: String
    ): Boolean {
        val result = if (existing == null) {
            repository.addBranch(name, city, latitude, longitude, radiusMeters, actorId)
        } else {
            repository.updateBranch(
                existing.copy(
                    name = name, city = city, latitude = latitude, longitude = longitude,
                    geofenceRadiusMeters = radiusMeters, officeWifiSsid = wifiSsid, qrCodeToken = qrToken
                ),
                actorId
            )
        }
        report(result)
        return result.first
    }

    fun deleteBranch(branchId: String) = report(repository.deleteBranch(branchId, actorId))

    // ------------------------------------------------------------------ CSV employee import

    fun previewEmployeeCsv(text: String): com.company.attendants.sync.CsvImportPreview? =
        repository.previewEmployeeCsv(text, actorId)

    /** Imports the ready rows. Returns true if at least one employee was added. */
    fun importEmployees(preview: com.company.attendants.sync.CsvImportPreview): Boolean {
        val (added, failed) = repository.importEmployees(preview, actorId)
        val msg = buildString {
            append("Imported $added employee(s).")
            if (failed.isNotEmpty()) append(" ${failed.size} failed: ${failed.take(3).joinToString("; ")}")
        }
        report((added > 0 && failed.isEmpty()) to msg)
        return added > 0
    }

    fun employeeCsvTemplate(): String = repository.employeeCsvTemplate()

    fun shareEmployeeCsvTemplate() {
        val res = repository.exportTextFile("employee_import_template.csv", repository.employeeCsvTemplate(), "text/csv")
        showBanner(res.message, isError = !res.success)
    }

    /** Opens the system file picker; [onText] receives the file content (null = cancelled / not supported). */
    fun pickCsvFile(onText: (String?) -> Unit) {
        viewModelScope.launch { onText(repository.pickTextFile()) }
    }

    /** Reads this phone's GPS position for setting a branch location. */
    fun useCurrentLocation(onResult: (com.company.attendants.core.platform.LocationFix?) -> Unit) {
        viewModelScope.launch {
            val fix = repository.currentLocation()
            if (fix == null) {
                showBanner("Could not read GPS. Allow location permission and try outdoors or near a window.", isError = true)
            }
            onResult(fix)
        }
    }

    fun getDocumentAlerts(): List<DocumentExpiryAlert> = repository.computeDocumentAlerts()
    fun getAllPayrollSlips(): List<PayrollSlip> = repository.computeAllPayrollSlips()
    fun getEmployeePayrollSlip(employeeId: String): PayrollSlip? = repository.computeEmployeePayrollSlip(employeeId)

    companion object {
        const val AUTO_SYNC_INTERVAL_MS = 30_000L
    }
}

private const val MSG_NO_FACE_PHOTO = "No face photo registered yet. Ask HR to add your photo."
private const val MSG_NOT_MANAGEMENT = "This is not a management account. Go back and choose Employee."
private const val MSG_LOCAL_COMPANY_EXISTS = "A company already exists on this phone. Sign in instead."
private const val MSG_NO_LOCAL_COMPANY = "No company on this phone yet. Tap New company first, or enter your company server."
