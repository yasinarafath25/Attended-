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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.company.attendants.core.designsystem.BrandColors
import com.company.attendants.core.designsystem.CurrencyPickerButton
import com.company.attendants.core.i18n.AppStrings
import com.company.attendants.core.i18n.tr
import com.company.attendants.domain.model.AppLanguage
import com.company.attendants.domain.model.CurrencyCode
import com.company.attendants.presentation.Portal
import com.company.attendants.sync.ManagementRules

/** What HR fills in to create the company (the first admin account). */
data class CompanySignup(
    val companyName: String,
    val adminName: String,
    val adminCode: String,
    val pin: String,
    val currency: CurrencyCode,
    val setupCode: String
)

private enum class AuthStep { WELCOME, MANAGEMENT, EMPLOYEE }

/**
 * First screen of the app:
 *   1. Choose "Management" (owner / HR) or "Employee".
 *   2. Management: sign in, or create a new company (sign up). Employee: sign in with the ID + PIN from HR.
 */
@Composable
fun AuthScreen(
    strings: AppStrings,
    language: AppLanguage,
    darkMode: Boolean,
    onLanguageChange: (AppLanguage) -> Unit,
    onToggleDarkMode: () -> Unit,
    onLogin: (portal: Portal, identifier: String, pin: String) -> Unit,
    onSignup: (CompanySignup) -> Unit,
    serverUrl: String = "",
    isLoggingIn: Boolean = false,
    /** Returns false when the address is rejected (the reason is shown as a banner). */
    onServerUrlChange: (String) -> Boolean = { true }
) {
    var step by rememberSaveable { mutableStateOf(AuthStep.WELCOME) }
    var serverField by remember(serverUrl) { mutableStateOf(serverUrl) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
    ) {
        Header(strings, language, darkMode, onLanguageChange, onToggleDarkMode)

        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when (step) {
                AuthStep.WELCOME -> {
                    Text(
                        tr("আপনি কে? বাছাই করুন", "Who are you? Choose one", "من أنت؟ اختر"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    PortalCard(
                        icon = Icons.Rounded.AdminPanelSettings,
                        color = BrandColors.EmeraldPrimary,
                        title = tr("ম্যানেজমেন্ট", "Management", "الإدارة"),
                        subtitle = tr(
                            "মালিক / এইচআর — পুরো কোম্পানি দেখা ও নিয়ন্ত্রণ, কর্মী যোগ, হাজিরা, বেতন। নতুন কোম্পানি খুলতেও এখানে।",
                            "Owner / HR — see and control the whole company: staff, attendance, payroll. Create a new company here too.",
                            "المالك / الموارد البشرية — إدارة الشركة كاملة. وإنشاء شركة جديدة."
                        ),
                        onClick = { step = AuthStep.MANAGEMENT }
                    )
                    PortalCard(
                        icon = Icons.Rounded.Person,
                        color = BrandColors.InfoBlue,
                        title = tr("কর্মী (এমপ্লয়ি)", "Employee", "موظف"),
                        subtitle = tr(
                            "এইচআরের দেওয়া আইডি ও PIN দিয়ে ঢুকুন — নিজের হাজিরা, ছুটি, বেতন দেখুন।",
                            "Sign in with the ID and PIN from HR — your own attendance, leave and pay.",
                            "ادخل بالرقم و PIN من الموارد البشرية — حضورك وإجازاتك وراتبك."
                        ),
                        onClick = { step = AuthStep.EMPLOYEE }
                    )
                }

                AuthStep.EMPLOYEE -> {
                    BackRow(tr("কর্মী লগইন", "Employee sign-in", "دخول الموظف")) { step = AuthStep.WELCOME }
                    LoginCard(
                        title = tr("আপনার আইডি ও PIN দিন", "Enter your ID and PIN", "أدخل رقمك و PIN"),
                        idLabel = tr("এমপ্লয়ি আইডি (যেমন EMP001) বা ফোন", "Employee ID (e.g. EMP001) or phone", "رقم الموظف أو الهاتف"),
                        isLoggingIn = isLoggingIn,
                        serverField = serverField,
                        onServerField = { serverField = it },
                        strings = strings
                    ) { id, pin -> if (onServerUrlChange(serverField)) onLogin(Portal.EMPLOYEE, id, pin) }
                    Text(
                        tr(
                            "আইডি বা PIN জানা না থাকলে এইচআরের কাছে চান। কর্মীরা নিজে অ্যাকাউন্ট খুলতে পারেন না।",
                            "Don't have an ID or PIN? Ask HR. Employees can't create accounts themselves.",
                            "لا تملك رقمًا؟ اطلبه من الموارد البشرية."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                AuthStep.MANAGEMENT -> {
                    BackRow(tr("ম্যানেজমেন্ট", "Management", "الإدارة")) { step = AuthStep.WELCOME }
                    var signup by rememberSaveable { mutableStateOf(false) }
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !signup, onClick = { signup = false },
                            shape = SegmentedButtonDefaults.itemShape(0, 2)
                        ) { Text(tr("লগইন", "Sign in", "دخول"), maxLines = 1) }
                        SegmentedButton(
                            selected = signup, onClick = { signup = true },
                            shape = SegmentedButtonDefaults.itemShape(1, 2)
                        ) { Text(tr("নতুন কোম্পানি", "New company", "شركة جديدة"), maxLines = 1) }
                    }
                    if (!signup) {
                        LoginCard(
                            title = tr("ম্যানেজমেন্ট লগইন", "Management sign-in", "دخول الإدارة"),
                            idLabel = tr("অ্যাডমিন / এইচআর আইডি (যেমন ADMIN)", "Admin / HR ID (e.g. ADMIN)", "رقم المسؤول"),
                            isLoggingIn = isLoggingIn,
                            serverField = serverField,
                            onServerField = { serverField = it },
                            strings = strings
                        ) { id, pin -> if (onServerUrlChange(serverField)) onLogin(Portal.MANAGEMENT, id, pin) }
                        TextButton(onClick = { signup = true }) {
                            Text(tr("কোম্পানি এখনো খোলা হয়নি? নতুন কোম্পানি খুলুন →", "No company yet? Create one →", "لا توجد شركة؟ أنشئ واحدة ←"))
                        }
                    } else {
                        SignupCard(
                            isLoggingIn = isLoggingIn,
                            serverField = serverField,
                            onServerField = { serverField = it }
                        ) { form -> if (onServerUrlChange(serverField)) onSignup(form) }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun Header(
    strings: AppStrings,
    language: AppLanguage,
    darkMode: Boolean,
    onLanguageChange: (AppLanguage) -> Unit,
    onToggleDarkMode: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(BrandColors.EmeraldDark, BrandColors.EmeraldPrimary)))
            .padding(horizontal = 20.dp, vertical = 24.dp)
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
                            label = { Text(lang.nativeLabel, color = if (language == lang) BrandColors.EmeraldDark else Color.White) }
                        )
                    }
                }
                IconButton(onClick = onToggleDarkMode) {
                    Icon(
                        if (darkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = strings.darkMode,
                        tint = Color.White
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    modifier = Modifier.size(54.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = BrandColors.GoldContainer, modifier = Modifier.size(32.dp))
                }
                Column {
                    Text(strings.appTitle, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(strings.appTagline, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
                }
            }
        }
    }
}

@Composable
private fun PortalCard(icon: ImageVector, color: Color, title: String, subtitle: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(54.dp).clip(CircleShape).background(color.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) { Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(30.dp)) }
            Spacer(Modifier.size(14.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null)
        }
    }
}

@Composable
private fun BackRow(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("পিছনে", "Back", "رجوع")) }
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ServerField(value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(tr("কোম্পানির সার্ভার (ঐচ্ছিক)", "Company server (optional)", "خادم الشركة (اختياري)")) },
        // No example address inside the box: it looked like a real, filled-in value.
        supportingText = {
            Text(
                if (value.isBlank()) tr(
                    "ঐচ্ছিক। এখন খালি রাখুন — তথ্য শুধু এই ফোনে থাকবে। সার্ভার চালু হলে এখানে তার ঠিকানা লিখবেন (যেমন https://attendance.9starbd.com)।",
                    "Optional. Leave empty for now — data stays on this phone. When your server is ready, enter its address (e.g. https://attendance.example.com).",
                    "اختياري. اتركه فارغًا الآن — البيانات على هذا الهاتف فقط."
                )
                else tr("সার্ভার: সব ফোনে তথ্য মিলে যাবে", "Server: data syncs to all phones", "الخادم: مزامنة البيانات")
            )
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun LoginCard(
    title: String,
    idLabel: String,
    isLoggingIn: Boolean,
    serverField: String,
    onServerField: (String) -> Unit,
    strings: AppStrings,
    onSubmit: (String, String) -> Unit
) {
    var identifier by rememberSaveable { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    FormCard {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = identifier,
            onValueChange = { identifier = it },
            label = { Text(idLabel) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = pin,
            onValueChange = { v -> pin = v.filter { it.isDigit() }.take(ManagementRules.MAX_PIN) },
            label = { Text(strings.pinHint) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth()
        )
        ServerField(serverField, onServerField)
        Button(
            enabled = !isLoggingIn,
            onClick = { onSubmit(identifier.trim(), pin) },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Rounded.VerifiedUser, contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text(if (isLoggingIn) "..." else strings.loginButton, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SignupCard(
    isLoggingIn: Boolean,
    serverField: String,
    onServerField: (String) -> Unit,
    onSubmit: (CompanySignup) -> Unit
) {
    var company by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("ADMIN") }
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf(CurrencyCode.BDT) }
    var setupCode by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val msgCompany = tr("কোম্পানির নাম লিখুন।", "Enter the company name.", "أدخل اسم الشركة.")
    val msgName = tr("আপনার নাম লিখুন।", "Enter your name.", "أدخل اسمك.")
    val msgCode = tr("অ্যাডমিন আইডি লিখুন (ফাঁকা জায়গা ছাড়া)।", "Enter an admin ID (no spaces).", "أدخل رقم المسؤول بدون مسافات.")
    val msgPin = tr("PIN ${ManagementRules.MIN_PIN}-${ManagementRules.MAX_PIN} অঙ্কের হতে হবে।", "PIN must be ${ManagementRules.MIN_PIN}-${ManagementRules.MAX_PIN} digits.", "يجب أن يكون PIN من ${ManagementRules.MIN_PIN} إلى ${ManagementRules.MAX_PIN} أرقام.")
    val msgPin2 = tr("দুইবার একই PIN দিন।", "The two PINs don't match.", "رقما PIN غير متطابقين.")
    val msgSetup = tr("সার্ভারের সেটআপ কোড দিন (সার্ভার চালুর লগে লেখা থাকে)।", "Enter the server's setup code (shown in the server log).", "أدخل رمز الإعداد من سجل الخادم.")

    FormCard {
        Text(tr("নতুন কোম্পানি খুলুন", "Create your company", "إنشاء شركتك"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            tr(
                "আপনি এই কোম্পানির প্রধান অ্যাডমিন হবেন। পরে ম্যানেজমেন্ট থেকে কর্মী, এইচআর, অফিস ও শিফট যোগ করবেন।",
                "You become the main admin. Then add staff, HR, offices and shifts from Management.",
                "ستكون المسؤول الرئيسي. ثم أضف الموظفين والفروع من الإدارة."
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(company, { company = it }, label = { Text(tr("কোম্পানির নাম *", "Company name *", "اسم الشركة *")) },
            leadingIcon = { Icon(Icons.Rounded.Business, contentDescription = null) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(name, { name = it }, label = { Text(tr("আপনার নাম *", "Your name *", "اسمك *")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            code, { code = it.uppercase().filter { c -> !c.isWhitespace() }.take(20) },
            label = { Text(tr("আপনার লগইন আইডি *", "Your sign-in ID *", "رقم الدخول *")) },
            supportingText = { Text(tr("এটা দিয়েই পরে লগইন করবেন", "You'll sign in with this", "ستدخل به لاحقًا")) },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                pin, { v -> pin = v.filter { it.isDigit() }.take(ManagementRules.MAX_PIN) },
                label = { Text("PIN *") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                pin2, { v -> pin2 = v.filter { it.isDigit() }.take(ManagementRules.MAX_PIN) },
                label = { Text(tr("আবার PIN *", "PIN again *", "تأكيد PIN *")) }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.weight(1f)
            )
        }
        Text(tr("বেতনের মুদ্রা", "Salary currency", "عملة الرواتب"), style = MaterialTheme.typography.labelMedium)
        CurrencyPickerButton(currency, { currency = it })
        ServerField(serverField, onServerField)
        if (serverField.isNotBlank()) {
            OutlinedTextField(
                setupCode, { setupCode = it.trim().uppercase() },
                label = { Text(tr("সার্ভার সেটআপ কোড *", "Server setup code *", "رمز إعداد الخادم *")) },
                supportingText = { Text(tr("প্রথমবার সার্ভার চালুর সময় লগে লেখা থাকে (SETUP CODE)", "Printed in the server log on first start (SETUP CODE)", "يظهر في سجل الخادم")) },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
        }
        error?.let { Text(it, color = BrandColors.DangerRed, style = MaterialTheme.typography.bodySmall) }
        Button(
            enabled = !isLoggingIn,
            onClick = {
                error = when {
                    company.isBlank() -> msgCompany
                    name.isBlank() -> msgName
                    code.isBlank() -> msgCode
                    ManagementRules.validatePin(pin) != null -> msgPin
                    pin != pin2 -> msgPin2
                    serverField.isNotBlank() && setupCode.isBlank() -> msgSetup
                    else -> null
                }
                if (error == null) onSubmit(CompanySignup(company.trim(), name.trim(), code.trim(), pin, currency, setupCode))
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(if (isLoggingIn) "..." else tr("কোম্পানি খুলুন ও ঢুকুন", "Create company & sign in", "إنشاء الشركة والدخول"), fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun FormCard(content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
    }
}
