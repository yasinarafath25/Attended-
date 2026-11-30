package com.company.attendants.feature.employee

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AssignmentTurnedIn
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.company.attendants.core.designsystem.BrandColors
import com.company.attendants.core.designsystem.KpiTile
import com.company.attendants.core.designsystem.SectionHeader
import com.company.attendants.core.designsystem.StatusPill
import com.company.attendants.core.i18n.AppStrings
import com.company.attendants.data.repository.AttendanceStateSnapshot
import com.company.attendants.domain.engine.AttendanceAndPayrollEngine
import com.company.attendants.domain.model.AppLanguage
import com.company.attendants.domain.model.AttendanceStatus
import com.company.attendants.domain.model.Employee
import com.company.attendants.domain.model.ExpirySeverity
import com.company.attendants.domain.model.FieldTaskStatus
import com.company.attendants.domain.model.RequestStatus
import com.company.attendants.domain.model.RequestType
import com.company.attendants.presentation.AttendanceAppViewModel
import com.company.attendants.presentation.EmployeeTab
import kotlinx.coroutines.delay

@Composable
fun EmployeeWorkspace(
    tab: EmployeeTab,
    employee: Employee,
    snapshot: AttendanceStateSnapshot,
    strings: AppStrings,
    language: AppLanguage,
    viewModel: AttendanceAppViewModel,
    checkInBusy: Boolean = false
) {
    when (tab) {
        EmployeeTab.HOME -> EmployeeHomeTab(employee, snapshot, strings, language, viewModel, checkInBusy)
        EmployeeTab.CALENDAR -> EmployeeCalendarTab(employee, snapshot, strings, viewModel)
        EmployeeTab.REQUESTS -> EmployeeRequestsTab(employee, snapshot, strings, viewModel)
        EmployeeTab.PAYSLIP -> EmployeePayslipTab(employee, snapshot, strings, viewModel)
    }
}
