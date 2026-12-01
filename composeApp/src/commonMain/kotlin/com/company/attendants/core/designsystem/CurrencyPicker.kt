package com.company.attendants.core.designsystem

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.window.Dialog
import com.company.attendants.core.i18n.tr
import com.company.attendants.domain.model.CurrencyCode

/** One button showing the chosen currency; tapping it opens a searchable list of all world currencies. */
@Composable
fun CurrencyPickerButton(selected: CurrencyCode, onSelected: (CurrencyCode) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = modifier.fillMaxWidth()) {
        Text(
            "${selected.code} — ${selected.englishName}",
            modifier = Modifier.weight(1f),
            fontWeight = FontWeight.SemiBold
        )
        Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
    }
    if (open) {
        CurrencyPickerDialog(selected, onDismiss = { open = false }) {
            onSelected(it)
            open = false
        }
    }
}

@Composable
private fun CurrencyPickerDialog(selected: CurrencyCode, onDismiss: () -> Unit, onPick: (CurrencyCode) -> Unit) {
    var query by remember { mutableStateOf("") }
    val q = query.trim()
    val list = if (q.isEmpty()) {
        CurrencyCode.popular + CurrencyCode.entries.filter { it !in CurrencyCode.popular }.sortedBy { it.code }
    } else {
        CurrencyCode.entries.filter { it.code.contains(q, true) || it.englishName.contains(q, true) }
            .sortedBy { if (it.code.startsWith(q, true)) 0 else 1 }
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(20.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    tr("মুদ্রা বাছাই করুন", "Choose currency", "اختر العملة") + " (${CurrencyCode.entries.size})",
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text(tr("খুঁজুন: BDT, Taka, Riyal…", "Search: BDT, Taka, Riyal…", "ابحث: SAR، ريال…")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    if (q.isEmpty()) item {
                        Text(tr("বেশি ব্যবহৃত", "Most used", "الأكثر استخدامًا"), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(vertical = 4.dp))
                    }
                    items(list, key = { it.code }) { c ->
                        if (q.isEmpty() && c == CurrencyCode.entries.filter { it !in CurrencyCode.popular }.minByOrNull { it.code }) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Text(tr("সব মুদ্রা (A–Z)", "All currencies (A–Z)", "كل العملات"), style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(vertical = 4.dp))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onPick(c) }.padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(c.code, fontWeight = FontWeight.Bold, modifier = Modifier.width(52.dp))
                            Text(c.englishName, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            if (c == selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = BrandColors.EmeraldPrimary, modifier = Modifier.size(18.dp))
                        }
                    }
                    if (list.isEmpty()) item {
                        Text(tr("কিছু পাওয়া যায়নি", "Nothing found", "لا نتائج"), modifier = Modifier.padding(8.dp))
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text(tr("বন্ধ", "Close", "إغلاق")) }
                }
            }
        }
    }
}
