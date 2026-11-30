package com.company.attendants.feature.admin

import com.company.attendants.core.i18n.pick
import com.company.attendants.core.i18n.LocalAppLanguage
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.company.attendants.core.i18n.AppStrings
import com.company.attendants.domain.model.Branch
import com.company.attendants.presentation.AttendanceAppViewModel
import com.company.attendants.sync.ManagementRules
import kotlin.math.roundToInt

/** Add (existing == null) or edit a branch: name, GPS location, geofence radius, Wi-Fi and QR token. */
@Composable
internal fun BranchEditor(
    existing: Branch?,
    strings: AppStrings,
    viewModel: AttendanceAppViewModel,
    onClose: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val num = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    fun coord(v: Double?) = v?.takeIf { it != 0.0 }?.toString().orEmpty()

    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var city by remember { mutableStateOf(existing?.city.orEmpty()) }
    var lat by remember { mutableStateOf(coord(existing?.latitude)) }
    var lng by remember { mutableStateOf(coord(existing?.longitude)) }
    var radius by remember { mutableStateOf((existing?.geofenceRadiusMeters ?: 150.0).roundToInt().toString()) }
    var wifi by remember { mutableStateOf(existing?.officeWifiSsid.orEmpty()) }
    var qr by remember { mutableStateOf(existing?.qrCodeToken.orEmpty()) }
    var gpsNote by remember { mutableStateOf<String?>(null) }
    var locating by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun save() {
        val la = lat.trim().toDoubleOrNull()
        val lo = lng.trim().toDoubleOrNull()
        val r = radius.trim().toDoubleOrNull()
        error = when {
            la == null || lo == null -> pick(lang, "অক্ষাংশ ও দ্রাঘিমাংশ লিখুন, অথবা \"আমার বর্তমান লোকেশন নিন\" চাপুন।", "Enter latitude and longitude (or tap 'Use my current location').", "Enter latitude and longitude (or tap 'Use my current location').")
            r == null -> pick(lang, "সীমা মিটারে সংখ্যায় লিখুন।", "Radius must be a number of meters.", "Radius must be a number of meters.")
            else -> ManagementRules.validateBranch(name, la, lo, r)
        }
        if (error != null) return
        if (viewModel.saveBranch(existing, name, city, la!!, lo!!, r!!, wifi, qr)) onClose()
        else error = viewModel.uiState.value.bannerMessage
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.cancel) }
            Text(
                if (existing == null) strings.addBranch else existing.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        EditorCard(pick(lang, "ব্রাঞ্চ", "Branch", "الفرع")) {
            Field(pick(lang, "ব্রাঞ্চের নাম *", "Branch name *", "اسم الفرع *"), name) { name = it }
            Field(pick(lang, "শহর", "City", "المدينة"), city) { city = it }
        }

        EditorCard(pick(lang, "লোকেশন ও হাজিরার সীমা", "Location & check-in area", "الموقع والنطاق")) {
            Text(
                pick(lang, "অফিসের ভিতরে দাঁড়িয়ে বোতাম চাপুন, অথবা Google Maps থেকে লোকেশন কপি করে বসান।", "Stand inside the office and tap the button, or paste coordinates from Google Maps.", "Stand inside the office and tap the button, or paste coordinates from Google Maps."),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(
                enabled = !locating,
                onClick = {
                    locating = true
                    gpsNote = pick(lang, "GPS পড়া হচ্ছে…", "Reading GPS…", "جارٍ قراءة GPS…")
                    viewModel.useCurrentLocation { fix ->
                        if (fix != null) {
                            lat = ((fix.latitude * 1_000_000).roundToInt() / 1_000_000.0).toString()
                            lng = ((fix.longitude * 1_000_000).roundToInt() / 1_000_000.0).toString()
                            gpsNote = pick(lang, "লোকেশন বসানো হয়েছে (নির্ভুলতা ±", "Location set (accuracy ±", "تم تحديد الموقع (±") + "${fix.accuracyMeters.roundToInt()} m)."
                        } else {
                            gpsNote = pick(lang, "GPS পাওয়া যায়নি — হাতে লিখুন বা আবার চেষ্টা করুন।", "GPS not available — enter coordinates manually or try again.", "GPS not available — enter coordinates manually or try again.")
                        }
                        locating = false
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text(pick(lang, "আমার বর্তমান লোকেশন নিন", "Use my current location", "استخدم موقعي الحالي"))
            }
            gpsNote?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(pick(lang, "অক্ষাংশ (Latitude) *", "Latitude *", "خط العرض *"), lat, num, Modifier.weight(1f)) { lat = it }
                Field(pick(lang, "দ্রাঘিমাংশ (Longitude) *", "Longitude *", "خط الطول *"), lng, num, Modifier.weight(1f)) { lng = it }
            }
            Field(pick(lang, "কত মিটারের মধ্যে হাজিরা দেওয়া যাবে *", "Check-in radius (metres) *", "نطاق الحضور (م) *"), radius, num) { radius = it }
            Text(
                "${ManagementRules.MIN_GEOFENCE_M.toInt()}–${ManagementRules.MAX_GEOFENCE_M.toInt()} m. " + pick(lang, "বেশিরভাগ অফিসে ১০০–২০০ মিটার ঠিক।", "100–200 m suits most offices.", "100–200 m suits most offices."),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (existing != null) {
            EditorCard(pick(lang, "অফিসের Wi-Fi ও QR (ঐচ্ছিক)", "Office Wi-Fi & QR (optional)", "Wi-Fi و QR")) {
                Field(pick(lang, "অফিসের Wi-Fi এর নাম", "Office Wi-Fi name (SSID)", "اسم Wi-Fi"), wifi) { wifi = it }
                Field(pick(lang, "QR কোড", "QR code token", "رمز QR"), qr) { qr = it }
            }
        }

        EditorActions(strings, error, onCancel = onClose, onSave = ::save)
        Spacer(Modifier.size(24.dp).fillMaxWidth())
    }
}
