package com.company.attendants

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Approval
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.company.attendants.core.designsystem.AttendantsTheme
import com.company.attendants.core.designsystem.BrandColors
import com.company.attendants.core.i18n.LocalAppLanguage
import com.company.attendants.core.i18n.Messages
import com.company.attendants.core.i18n.stringsFor
import com.company.attendants.core.i18n.tr
import com.company.attendants.domain.model.AppLanguage
import com.company.attendants.domain.model.RequestStatus
import com.company.attendants.feature.admin.AdminWorkspace
import com.company.attendants.feature.auth.AuthScreen
import com.company.attendants.feature.employee.EmployeeWorkspace
import com.company.attendants.feature.face.FaceVerificationScreen
import com.company.attendants.presentation.AdminTab
import com.company.attendants.presentation.AttendanceAppViewModel
import com.company.attendants.presentation.EmployeeTab
import com.company.attendants.presentation.FaceCaptureMode
import com.company.attendants.presentation.WorkspaceMode
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(
    viewModel: AttendanceAppViewModel = viewModel { AttendanceAppViewModel() }
) {
    val uiState by viewModel.uiState.collectAsState()
    val snapshot by viewModel.data.collectAsState()
    val sync by viewModel.syncStatus.collectAsState()
    val strings = stringsFor(uiState.language)
    val currentEmployee = uiState.loggedInEmployeeId?.let { id -> snapshot.employees.firstOrNull { it.id == id } }
    val pendingApprovalsCount = snapshot.requests.count { it.status == RequestStatus.PENDING }

    // Success messages disappear by themselves; errors stay until closed.
    LaunchedEffect(uiState.bannerMessage, uiState.bannerIsError) {
        if (uiState.bannerMessage != null && !uiState.bannerIsError) {
            delay(4500)
            viewModel.clearBanner()
        }
    }

    CompositionLocalProvider(LocalAppLanguage provides uiState.language) {
        AttendantsTheme(darkTheme = uiState.darkMode, language = uiState.language) {
            val banner: @Composable (Modifier) -> Unit = { mod ->
                uiState.bannerMessage?.let { msg ->
                    StatusBanner(Messages.localize(msg, uiState.language), uiState.bannerIsError, viewModel::clearBanner, mod)
                }
            }

            if (currentEmployee == null) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AuthScreen(
                        strings = strings,
                        language = uiState.language,
                        darkMode = uiState.darkMode,
                        deviceId = viewModel.deviceId,
                        employees = snapshot.employees,
                        onLanguageChange = viewModel::setLanguage,
                        onToggleDarkMode = viewModel::toggleDarkMode,
                        onLogin = viewModel::loginWithCredentials,
                        onQuickLogin = viewModel::quickLogin,
                        serverUrl = sync.serverUrl,
                        isLoggingIn = uiState.isLoggingIn,
                        onServerUrlChange = viewModel::setServerUrl
                    )
                    banner(Modifier.align(Alignment.BottomCenter).padding(16.dp))
                }
                return@AttendantsTheme
            }

            // Full-screen face camera during check-in.
            uiState.faceCapture?.let { mode ->
                FaceVerificationScreen(
                    isFieldVisit = mode == FaceCaptureMode.FIELD,
                    isCheckOut = mode == FaceCaptureMode.CHECK_OUT,
                    breakStart = when (mode) {
                        FaceCaptureMode.BREAK_START -> true
                        FaceCaptureMode.BREAK_END -> false
                        else -> null
                    },
                    onCaptured = viewModel::onFaceCaptured,
                    onFailed = viewModel::faceCaptureFailed,
                    onCancel = viewModel::cancelFaceCapture,
                    enrollName = if (mode == FaceCaptureMode.ENROLL) {
                        snapshot.employees.firstOrNull { it.id == uiState.faceEnrollFor }?.localizedName(uiState.language) ?: ""
                    } else null
                )
                return@AttendantsTheme
            }
            // "Matching your face…" while the server compares the photo.
            if (uiState.faceBusy) {
                androidx.compose.ui.window.Dialog(onDismissRequest = {}) {
                    Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)) {
                        Row(modifier = Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(28.dp))
                            Spacer(Modifier.size(16.dp))
                            Text(
                                com.company.attendants.core.i18n.tr("মুখ মেলানো হচ্ছে…", "Matching face…", "جارٍ مطابقة الوجه…"),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
            }

            val isAdminMode = uiState.workspaceMode == WorkspaceMode.ADMIN
            var confirmLogout by remember { mutableStateOf(false) }

            Scaffold(
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                        title = {
                            Column {
                                Text(
                                    if (isAdminMode) tr("এইচআর প্যানেল", "HR panel", "لوحة الموارد البشرية") else tr("আমার হাজিরা", "My attendance", "حضوري"),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "${currentEmployee.localizedName(uiState.language)} • ${currentEmployee.employeeCode}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        actions = {
                            if (sync.serverMode) {
                                IconButton(onClick = viewModel::syncNow, enabled = !sync.isSyncing) {
                                    BadgedBox(badge = { if (sync.pendingCount > 0) Badge { Text("${sync.pendingCount}") } }) {
                                        Icon(
                                            imageVector = when {
                                                sync.isSyncing -> Icons.Rounded.CloudSync
                                                sync.lastError != null || sync.pendingCount > 0 -> Icons.Rounded.CloudOff
                                                else -> Icons.Rounded.CloudDone
                                            },
                                            contentDescription = tr("সিঙ্ক", "Sync", "مزامنة"),
                                            tint = if (sync.lastError != null) BrandColors.DangerRed else BrandColors.EmeraldPrimary
                                        )
                                    }
                                }
                            }
                            TextButton(onClick = {
                                viewModel.setLanguage(
                                    when (uiState.language) {
                                        AppLanguage.BANGLA -> AppLanguage.ENGLISH
                                        AppLanguage.ENGLISH -> AppLanguage.ARABIC
                                        AppLanguage.ARABIC -> AppLanguage.BANGLA
                                    }
                                )
                            }) { Text(uiState.language.nativeLabel, fontWeight = FontWeight.Bold) }
                            IconButton(onClick = viewModel::toggleDarkMode) {
                                Icon(if (uiState.darkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode, contentDescription = strings.darkMode)
                            }
                            IconButton(onClick = { confirmLogout = true }) {
                                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = strings.logout)
                            }
                        }
                    )
                },
                bottomBar = {
                    NavigationBar {
                        if (!isAdminMode) {
                            NavItem(uiState.employeeTab == EmployeeTab.HOME, Icons.Rounded.Fingerprint, tr("হাজিরা", "Check in", "الحضور")) { viewModel.selectEmployeeTab(EmployeeTab.HOME) }
                            NavItem(uiState.employeeTab == EmployeeTab.REQUESTS, Icons.Rounded.EventNote, tr("আবেদন", "Requests", "الطلبات")) { viewModel.selectEmployeeTab(EmployeeTab.REQUESTS) }
                            NavItem(uiState.employeeTab == EmployeeTab.CALENDAR, Icons.Rounded.CalendarMonth, tr("আমার মাস", "My month", "شهري")) { viewModel.selectEmployeeTab(EmployeeTab.CALENDAR) }
                            NavItem(uiState.employeeTab == EmployeeTab.PAYSLIP, Icons.Rounded.Payments, tr("বেতন", "Salary", "الراتب")) { viewModel.selectEmployeeTab(EmployeeTab.PAYSLIP) }
                        } else {
                            NavItem(uiState.adminTab == AdminTab.DASHBOARD, Icons.Rounded.Home, tr("হোম", "Home", "الرئيسية")) { viewModel.selectAdminTab(AdminTab.DASHBOARD) }
                            NavItem(uiState.adminTab == AdminTab.APPROVALS, Icons.Rounded.Approval, tr("অনুমোদন", "Approvals", "الموافقات"), badge = pendingApprovalsCount) { viewModel.selectAdminTab(AdminTab.APPROVALS) }
                            NavItem(uiState.adminTab == AdminTab.TEAM, Icons.Rounded.Groups, tr("কর্মী", "People", "الموظفون")) { viewModel.selectAdminTab(AdminTab.TEAM) }
                            NavItem(uiState.adminTab == AdminTab.MORE, Icons.Rounded.MoreHoriz, tr("আরো", "More", "المزيد")) { viewModel.selectAdminTab(AdminTab.MORE) }
                        }
                    }
                }
            ) { innerPadding ->
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Admins can also use the app as an employee (their own attendance) — clearly labelled.
                        if (currentEmployee.role.hasAdminAccess) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.End
                            ) {
                                OutlinedButton(onClick = viewModel::toggleWorkspaceMode) {
                                    Text(
                                        if (isAdminMode) tr("নিজের হাজিরা দিন →", "My own attendance →", "حضوري الشخصي ←")
                                        else tr("← এইচআর প্যানেলে ফিরুন", "← Back to HR panel", "→ لوحة الموارد البشرية"),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            if (!isAdminMode) {
                                EmployeeWorkspace(
                                    tab = uiState.employeeTab,
                                    employee = currentEmployee,
                                    snapshot = snapshot,
                                    strings = strings,
                                    language = uiState.language,
                                    viewModel = viewModel,
                                    checkInBusy = uiState.checkInBusy
                                )
                            } else {
                                AdminWorkspace(
                                    tab = uiState.adminTab,
                                    tool = uiState.adminTool,
                                    snapshot = snapshot,
                                    strings = strings,
                                    language = uiState.language,
                                    lastEosbResult = uiState.lastEosbResult,
                                    viewModel = viewModel
                                )
                            }
                        }
                    }
                    banner(Modifier.align(Alignment.BottomCenter).padding(12.dp))
                }
            }

            if (confirmLogout) {
                AlertDialog(
                    onDismissRequest = { confirmLogout = false },
                    title = { Text(tr("লগআউট করবেন?", "Log out?", "تسجيل الخروج؟")) },
                    text = { Text(tr("আবার ঢুকতে কোড ও PIN লাগবে।", "You'll need your code and PIN to sign in again.", "ستحتاج الرمز وPIN للدخول.")) },
                    confirmButton = {
                        TextButton(onClick = { confirmLogout = false; viewModel.logout() }) { Text(tr("লগআউট", "Log out", "خروج")) }
                    },
                    dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text(tr("না", "No", "لا")) } }
                )
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.NavItem(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    badge: Int = 0,
    onClick: () -> Unit
) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = {
            if (badge > 0) BadgedBox(badge = { Badge { Text("$badge") } }) { Icon(icon, contentDescription = null) }
            else Icon(icon, contentDescription = null)
        },
        label = { Text(label, maxLines = 1) }
    )
}

@Composable
private fun StatusBanner(message: String, isError: Boolean, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (isError) BrandColors.DangerRed else BrandColors.EmeraldDark,
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(message, color = Color.White, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }
}
