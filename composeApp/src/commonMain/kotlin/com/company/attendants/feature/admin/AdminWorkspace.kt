package com.company.attendants.feature.admin

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.company.attendants.core.designsystem.BrandColors
import com.company.attendants.core.designsystem.KpiTile
import com.company.attendants.core.designsystem.SectionHeader
import com.company.attendants.core.designsystem.StatusPill
import com.company.attendants.core.i18n.AppStrings
import com.company.attendants.data.repository.AttendanceStateSnapshot
import com.company.attendants.domain.engine.AttendanceAndPayrollEngine
import com.company.attendants.domain.engine.EosbResult
import com.company.attendants.domain.model.AppLanguage
import com.company.attendants.domain.model.AssetCategory
import com.company.attendants.domain.model.AttendanceStatus
import com.company.attendants.domain.model.ExpirySeverity
import com.company.attendants.domain.model.HrLetterType
import com.company.attendants.domain.model.NotificationChannel
import com.company.attendants.domain.model.RequestStatus
import com.company.attendants.presentation.AdminTab
import com.company.attendants.presentation.AdminTool
import com.company.attendants.presentation.AttendanceAppViewModel

@Composable
fun AdminWorkspace(
    tab: AdminTab,
    tool: AdminTool?,
    snapshot: AttendanceStateSnapshot,
    strings: AppStrings,
    language: AppLanguage,
    lastEosbResult: EosbResult?,
    viewModel: AttendanceAppViewModel
) {
    when (tab) {
        AdminTab.DASHBOARD -> AdminDashboardTab(snapshot, strings, viewModel)
        AdminTab.APPROVALS -> AdminApprovalsTab(snapshot, strings, language, viewModel)
        AdminTab.TEAM -> AdminTeamTab(snapshot, strings, language, viewModel)
        AdminTab.MORE -> AdminMoreTab(tool, snapshot, strings, language, lastEosbResult, viewModel)
    }
}
