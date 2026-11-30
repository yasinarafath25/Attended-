package com.company.attendants.feature.admin

import com.company.attendants.core.i18n.pick
import com.company.attendants.core.i18n.LocalAppLanguage
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.company.attendants.core.designsystem.BrandColors
import com.company.attendants.core.i18n.AppStrings
import com.company.attendants.presentation.AttendanceAppViewModel
import com.company.attendants.sync.CsvImportPreview
import com.company.attendants.sync.EmployeeCsv

/** Bulk-add employees from a CSV file (or pasted CSV text): check every row first, then import. */
@Composable
internal fun EmployeeImportScreen(
    strings: AppStrings,
    viewModel: AttendanceAppViewModel,
    onClose: () -> Unit
) {
    val lang = LocalAppLanguage.current
    var text by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<CsvImportPreview?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    val clipboard = LocalClipboardManager.current

    fun check(content: String) {
        text = content
        preview = viewModel.previewEmployeeCsv(content)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.cancel) }
                Text(pick(lang, "অনেক কর্মী একসাথে যোগ", "Add many employees", "إضافة موظفين"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }

        item {
            EditorCard(pick(lang, "১. টেমপ্লেট নিন", "1. Get the template", "1. القالب")) {
                Text(
                    pick(lang, "Excel বা Google Sheets-এ পূরণ করে \"CSV UTF-8\" হিসেবে সেভ করুন। অবশ্যই লাগবে: ", "Fill it in Excel or Google Sheets, then save as \"CSV UTF-8\". Required columns: ", "Fill it in Excel or Google Sheets, then save as \"CSV UTF-8\". Required columns: ") +
                        EmployeeCsv.REQUIRED.joinToString() + pick(lang, "। branch ও shift-এ কর্মী ট্যাবের নাম হুবহু লিখুন।", ". Branch and shift must match names in the People tab.", ". Branch and shift must match names in the People tab."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = viewModel::shareEmployeeCsvTemplate, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(pick(lang, "ফাইল শেয়ার", "Share file", "مشاركة"))
                    }
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(viewModel.employeeCsvTemplate()))
                            note = pick(lang, "টেমপ্লেট কপি হয়েছে।", "Template copied to clipboard.", "تم النسخ.")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(pick(lang, "কপি", "Copy", "نسخ"))
                    }
                }
            }
        }

        item {
            EditorCard(pick(lang, "২. পূরণ করা ফাইল দিন", "2. Choose the filled file", "2. اختر الملف")) {
                Button(
                    onClick = {
                        note = null
                        viewModel.pickCsvFile { content ->
                            if (content == null) note = pick(lang, "ফাইল পড়া যায়নি। নিচে CSV লেখাটি পেস্টও করতে পারেন।", "No file read. You can also paste the CSV text below.", "No file read. You can also paste the CSV text below.")
                            else check(content)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(pick(lang, "CSV ফাইল বাছাই করুন", "Choose CSV file", "اختر ملف CSV"))
                }
                Text(pick(lang, "…অথবা CSV লেখা পেস্ট করুন:", "…or paste CSV text:", "…أو الصق النص:"), style = MaterialTheme.typography.labelSmall)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it; preview = null },
                    placeholder = { Text(EmployeeCsv.REQUIRED.joinToString(",")) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp, max = 220.dp)
                )
                OutlinedButton(onClick = { check(text) }, enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                    Text(pick(lang, "যাচাই করুন", "Check rows", "تحقق"))
                }
                note?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
            }
        }

        val pv = preview
        if (pv != null) {
            item {
                EditorCard(pick(lang, "৩. দেখে নিন", "3. Review", "3. المراجعة")) {
                    if (pv.fileError != null) {
                        Text(pv.fileError!!, color = BrandColors.DangerRed, style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text(
                            com.company.attendants.core.i18n.localDigits("${pv.readyRows.size}", lang) + pick(lang, " জন ঠিক আছে • ", " ready • ", " جاهز • ") + com.company.attendants.core.i18n.localDigits("${pv.errorCount}", lang) + pick(lang, "টিতে সমস্যা (সেগুলো বাদ যাবে)", " with problems (skipped)", " بها مشاكل"),
                            fontWeight = FontWeight.SemiBold
                        )
                        Button(
                            onClick = { if (viewModel.importEmployees(pv)) onClose() },
                            enabled = pv.readyRows.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(com.company.attendants.core.i18n.localDigits("${pv.readyRows.size}", lang) + pick(lang, " জন কর্মী যোগ করুন", " employee(s) — import", " موظف — استيراد"), fontWeight = FontWeight.Bold)
                        }
                        if (pv.errorCount > 0) {
                            TextButton(onClick = { preview = pv.copy(rows = pv.rows.sortedBy { it.isReady }) }) {
                                Text(pick(lang, "সমস্যাগুলো আগে দেখান", "Show problems first", "المشاكل أولاً"))
                            }
                        }
                    }
                }
            }
            items(pv.rows, key = { it.line }) { row ->
                OutlinedCard(shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (row.isReady) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
                            contentDescription = null,
                            tint = if (row.isReady) BrandColors.EmeraldPrimary else BrandColors.DangerRed,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.size(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                pick(lang, "লাইন ", "Line ", "سطر ") + "${row.line}: ${row.employeeCode.ifBlank { "?" }} • ${row.fullName.ifBlank { "?" }}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            row.error?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = BrandColors.DangerRed) }
                        }
                    }
                }
            }
        }
    }
}
