package com.company.attendants.core.i18n

import com.company.attendants.domain.model.AppLanguage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Every message a user can see must come out in Bangla and Arabic, not English. */
class MessagesTest {
    private val samples = listOf(
        "Enter your employee code and PIN.",
        "Please sign in again.",
        "Account no longer exists.",
        "This account is deactivated. Contact HR.",
        "Device id is required.",
        "Unsynced changes exist — sync them before changing server.",
        "You have changes not yet synced. Connect to the internet and sync before signing out.",
        "Reset is only available in demo mode. Server data is managed on the server.",
        "Too many changes in one request (max 200).",
        "Device bound.",
        "Device binding reset. Employee can sign in from a new phone.",
        "Could not read GPS. Allow location permission and try outdoors or near a window.",
        "Camera unavailable on this device.",
        "No branch configured.",
        "Shift already checked out.",
        "Outside branch geofence (420.5m > 150m).",
        "Break ended (15 min)",
        "Too many wrong attempts. Try again in 15 minute(s).",
        "Face matching is not available on the server.",
        "Face photo is clear.",
        "Face photo saved.",
        "Face does not match the registered photo. Attendance not recorded.",
        "No face photo registered yet. Ask HR to add your photo.",
        "Photo is missing.",
        "Employee not found",
        "Record not found",
        "Request was already reviewed.",
        "No change.",
        "Payslip unavailable",
        "Employee EMP205 added.",
        "Saved EMP205.",
        "PIN updated for EMP205.",
        "Cannot deactivate the last active Super Admin.",
        "Added new branch: Gulshan",
        "Branch Gulshan saved.",
        "Branch Gulshan deleted.",
        "A branch named Gulshan already exists.",
        "Branch has 3 employee(s). Move them to another branch first.",
        "At least one shift must remain.",
        "Shift 'Morning' deleted.",
        "Shift is assigned to 4 employee(s). Move them to another shift first.",
        "Company name updated.",
        "Attendance overridden and recorded in Audit Log.",
        "Amounts must be greater than zero.",
        "Salafa advance added; monthly installment linked to payroll.",
        "Notice broadcast via WHATSAPP, SMS.",
        "SALARY CERTIFICATE issued (HR-2026-0012).",
        "Could not issue letter."
    )

    @Test
    fun everyUserMessageIsTranslated() {
        val missing = samples.filter { Messages.localize(it, AppLanguage.BANGLA) == it }
        assertTrue(missing.isEmpty(), "No Bangla for: $missing")
        val missingAr = samples.filter { Messages.localize(it, AppLanguage.ARABIC) == it }
        assertTrue(missingAr.isEmpty(), "No Arabic for: $missingAr")
    }

    @Test
    fun detailsAreKeptAndEnglishIsUnchanged() {
        assertTrue(Messages.localize("Employee EMP205 added.", AppLanguage.BANGLA).contains("EMP205"))
        assertTrue(Messages.localize("Branch has 3 employee(s). Move them to another branch first.", AppLanguage.BANGLA).contains("3"))
        assertEquals("Device bound.", Messages.localize("Device bound.", AppLanguage.ENGLISH))
        assertNotEquals("Device bound.", Messages.localize("Device bound.", AppLanguage.BANGLA))
    }
}
