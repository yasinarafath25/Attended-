package com.company.attendants.data.repository

import com.company.attendants.core.platform.BiometricAuthResult
import com.company.attendants.core.platform.ExportResult
import com.company.attendants.core.platform.LocationFix
import com.company.attendants.core.platform.PlatformBridge
import com.company.attendants.core.storage.InMemoryKeyValueStore
import com.company.attendants.core.storage.StorageKeys
import com.company.attendants.domain.model.RequestType
import com.company.attendants.domain.model.VerificationMethod
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class FakeBridge : PlatformBridge {
    override val platformName = "Test"
    override fun getStableDeviceId() = "TEST-DEVICE"
    override suspend fun authenticateBiometric(title: String, subtitle: String) =
        BiometricAuthResult(true, VerificationMethod.PIN_CODE, "ok")
    override suspend fun captureCurrentLocation(fallbackLat: Double, fallbackLng: Double) =
        LocationFix(fallbackLat, fallbackLng, isMock = false, accuracyMeters = 5f)
    override fun exportAndShareTextFile(fileName: String, content: String, mimeType: String) =
        ExportResult(true, fileName, "ok")
    override fun exportAndSharePdf(fileName: String, title: String, lines: List<String>) =
        ExportResult(true, fileName, "ok")
}

class AttendanceRepositoryPersistenceTest {

    @Test
    fun firstLaunchUsesDemoSeed() {
        val repo = AttendanceRepository(FakeBridge(), InMemoryKeyValueStore(), persistenceScope = null)
        assertEquals(6, repo.state.value.employees.size)
    }

    @Test
    fun snapshotSurvivesRestart() {
        val store = InMemoryKeyValueStore()
        val first = AttendanceRepository(FakeBridge(), store, persistenceScope = null)
        val today = first.state.value.today
        first.submitRequest("EMP-02", RequestType.LEAVE_SICK, "Fever", "Doctor note", today, today)
        first.bindDeviceIfNeeded("EMP-01")
        first.persist()

        val second = AttendanceRepository(FakeBridge(), store, persistenceScope = null)
        val snap = second.state.value
        assertTrue(snap.requests.any { it.title == "Fever" })
        assertEquals("TEST-DEVICE", snap.employees.first { it.id == "EMP-01" }.boundDeviceId)
        assertEquals(first.state.value.attendanceRecords.size, snap.attendanceRecords.size)
        assertEquals(first.state.value.shifts, snap.shifts)
    }

    @Test
    fun corruptDataFallsBackToSeed() {
        val store = InMemoryKeyValueStore()
        store.putString(StorageKeys.SNAPSHOT, "{not json")
        val repo = AttendanceRepository(FakeBridge(), store, persistenceScope = null)
        assertEquals(6, repo.state.value.employees.size)
    }

    @Test
    fun resetClearsSavedData() {
        val store = InMemoryKeyValueStore()
        val repo = AttendanceRepository(FakeBridge(), store, persistenceScope = null)
        repo.persist()
        assertNotNull(store.getString(StorageKeys.SNAPSHOT))
        repo.resetToDemoData()
        assertNull(store.getString(StorageKeys.SNAPSHOT))
    }

    @Test
    fun generatedIdsAreUnique() {
        val repo = AttendanceRepository(FakeBridge(), InMemoryKeyValueStore(), persistenceScope = null)
        val today = repo.state.value.today
        repeat(5) { repo.submitRequest("EMP-02", RequestType.LEAVE_CASUAL, "R$it", "", today, today) }
        val ids = repo.state.value.requests.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }
}
