package com.company.attendants.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhonelinkLock
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.company.attendants.core.designsystem.BrandColors
import com.company.attendants.core.designsystem.StatusPill
import com.company.attendants.core.i18n.AppStrings
import com.company.attendants.domain.model.AppLanguage
import com.company.attendants.domain.model.Employee

@Composable
fun AuthScreen(
    strings: AppStrings,
    language: AppLanguage,
    darkMode: Boolean,
    deviceId: String,
    employees: List<Employee>,
    onLanguageChange: (AppLanguage) -> Unit,
    onToggleDarkMode: () -> Unit,
    onLogin: (identifier: String, pin: String) -> Unit,
    onQuickLogin: (employeeId: String) -> Unit,
    serverUrl: String = "",
    isLoggingIn: Boolean = false,
    /** Returns false when the address is rejected (the reason is shown as a banner). */
    onServerUrlChange: (String) -> Boolean = { true }
) {
    val serverMode = serverUrl.isNotBlank()
    var identifier by remember { mutableStateOf(if (serverMode) "" else "ADM001") }
    var pin by remember { mutableStateOf(if (serverMode) "" else "1234") }
    var serverField by remember(serverUrl) { mutableStateOf(serverUrl) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
    ) {
        // Brand Hero Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(BrandColors.EmeraldDark, BrandColors.EmeraldPrimary)
                    )
                )
                .padding(horizontal = 20.dp, vertical = 28.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = language == lang,
                                onClick = { onLanguageChange(lang) },
                                label = {
                                    Text(
                                        lang.nativeLabel,
                                        color = if (language == lang) BrandColors.EmeraldDark else Color.White
                                    )
                                }
                            )
                        }
                    }
                    IconButton(onClick = onToggleDarkMode) {
                        Icon(
                            imageVector = if (darkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = strings.darkMode,
                            tint = Color.White
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fingerprint,
                            contentDescription = null,
                            tint = BrandColors.GoldContainer,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Column {
                        Text(
                            text = strings.appTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = strings.appTagline,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhonelinkLock,
                        contentDescription = null,
                        tint = BrandColors.GoldContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${strings.deviceBindingLabel}: $deviceId",
                        style = MaterialTheme.typography.labelSmall,
                        color = BrandColors.GoldContainer
                    )
                }
            }
        }

        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Credential Login Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = strings.loginTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = identifier,
                        onValueChange = { identifier = it },
                        label = { Text(strings.employeeIdHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it },
                        label = { Text(strings.pinHint) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = serverField,
                        onValueChange = { serverField = it },
                        label = { Text(com.company.attendants.core.i18n.tr("কোম্পানির সার্ভার (এইচআর দেবেন)", "Company server (from HR)", "خادم الشركة")) },
                        placeholder = { Text("https://attendance.company.com") },
                        supportingText = {
                            Text(
                                if (serverField.isBlank()) com.company.attendants.core.i18n.tr("খালি রাখলে ডেমো: তথ্য শুধু এই ফোনে থাকবে", "Leave blank for demo: data stays on this phone", "اتركه فارغًا للتجربة")
                                else com.company.attendants.core.i18n.tr("কোম্পানির সার্ভার: সব ফোনে তথ্য মিলে যাবে", "Company server: data syncs to all phones", "خادم الشركة: مزامنة البيانات")
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = !isLoggingIn,
                        onClick = {
                            if (onServerUrlChange(serverField)) onLogin(identifier, pin)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text(if (isLoggingIn) "..." else strings.loginButton, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // 1-Tap Role Demo Switcher (demo mode only)
            if (!serverMode && serverField.isBlank()) {
            Text(
                text = strings.quickDemoAccess,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val featured = employees.take(4)
            featured.forEach { emp ->
                OutlinedCard(
                    onClick = { onQuickLogin(emp.id) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (emp.role.hasAdminAccess) BrandColors.EmeraldPrimary.copy(alpha = 0.14f)
                                        else BrandColors.InfoBlue.copy(alpha = 0.14f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (emp.role.hasAdminAccess) Icons.Rounded.AdminPanelSettings else Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = if (emp.role.hasAdminAccess) BrandColors.EmeraldPrimary else BrandColors.InfoBlue
                                )
                            }
                            Column {
                                Text(
                                    text = emp.localizedName(language),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${emp.employeeCode} • ${emp.designation} • PIN ${emp.pinCode}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        StatusPill(
                            text = emp.role.name.replace("_", " "),
                            color = if (emp.role.hasAdminAccess) BrandColors.EmeraldPrimary else BrandColors.InfoBlue
                        )
                    }
                }
            }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
