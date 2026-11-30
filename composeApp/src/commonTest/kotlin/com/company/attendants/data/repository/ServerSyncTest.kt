package com.company.attendants.data.repository

import com.company.attendants.core.platform.BiometricAuthResult
import com.company.attendants.core.platform.ExportResult
import com.company.attendants.core.platform.LocationFix
import com.company.attendants.core.platform.PlatformBridge
import com.company.attendants.core.storage.InMemoryKeyValueStore
import com.company.attendants.core.storage.StorageKeys
import com.company.attendants.data.remote.AttendanceApiClient
import com.company.attendants.data.seed.DemoSeedData
import com.company.attendants.domain.model.RequestType
import com.company.attendants.domain.model.VerificationMethod
import com.company.attendants.sync.ApiRoutes
import com.company.attendants.sync.CommandReducer
import com.company.attendants.sync.CommandResult
import com.company.attendants.sync.LoginResponse
import com.company.attendants.sync.SnapshotVisibility
import com.company.attendants.sync.SyncRequest
import com.company.attendants.sync.SyncResponse
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class TestBridge : PlatformBridge {
    override val platformName = "Test"
    override fun getStableDeviceId() = "TEST-PHONE-1"
    override suspend fun authenticateBiometric(title: String, subtitle: String) =
        BiometricAuthResult(true, VerificationMethod.PIN_CODE, "ok")
    override suspend fun captureCurrentLocation(fallbackLat: Double, fallbackLng: Double) =
        LocationFix(fallbackLat, fallbackLng, isMock = false, accuracyMeters = 5f)
    override fun exportAndShareTextFile(fileName: String, content: String, mimeType: String) = ExportResult(true, fileName, "ok")
    override fun exportAndSharePdf(fileName: String, title: String, lines: List<String>) = ExportResult(true, fileName, "ok")
}

/** Minimal in-memory stand-in for the Ktor server, using the same shared reducer. */
private class FakeServer {
    var online = true
    var syncCalls = 0
    var loginAs = "EMP-02"
    val batchSizes = mutableListOf<Int>()
    private val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
    var snapshot = DemoSeedData.create(today)
    private val applied = mutableSetOf<String>()
    private val json = SnapshotJson

    val engine = MockEngine { request ->
        if (!online) throw RuntimeException("no network")
        val path = request.url.encodedPath
        val headers = headersOf(HttpHeaders.ContentType, "application/json")
        val body = (request.body as? TextContent)?.text.orEmpty()
        when (path) {
            ApiRoutes.LOGIN -> {
                val emp = snapshot.employees.first { it.id == loginAs }
                respond(json.encodeToString(LoginResponse.serializer(),
                    LoginResponse("tok", emp.id, SnapshotVisibility.forViewer(snapshot, emp))), HttpStatusCode.OK, headers)
            }
            ApiRoutes.SYNC -> {
                syncCalls++
                val req = json.decodeFromString(SyncRequest.serializer(), body)
                batchSizes += req.commands.size
                val results = req.commands.map { env ->
                    if (!applied.add(env.id)) CommandResult(env.id, true, "dup") else {
                        val out = CommandReducer.apply(snapshot, env)
                        snapshot = out.snapshot.copy(attendanceRecords = out.snapshot.attendanceRecords.map { it.copy(synced = true) })
                        CommandResult(env.id, out.ok, out.message)
                    }
                }
                val emp = snapshot.employees.first { it.id == loginAs }
                respond(json.encodeToString(SyncResponse.serializer(),
                    SyncResponse(SnapshotVisibility.forViewer(snapshot, emp), results, "now")), HttpStatusCode.OK, headers)
            }
            else -> respond("", HttpStatusCode.NotFound)
        }
    }

    fun client(url: String) = AttendanceApiClient(url, HttpClient(engine) { install(ContentNegotiation) { json(SnapshotJson) } })
}

class ServerSyncTest {

    private fun repo(store: InMemoryKeyValueStore, server: FakeServer) =
        AttendanceRepository(TestBridge(), store, persistenceScope = null, apiFactory = server::client)

    @Test
    fun loginLoadsServerDataAndCommandsSyncUp() = runTest {
        val server = FakeServer()
        val store = InMemoryKeyValueStore()
        val r = repo(store, server)
        r.configureServer("http://server")
        val emp = r.serverLogin("EMP101", "1111")
        assertEquals("EMP-02", emp.id)
        assertEquals(listOf("EMP-02"), r.state.value.employees.map { it.id })

        val today = r.state.value.today
        r.submitRequest("EMP-02", RequestType.LEAVE_CASUAL, "Family", "", today, today)
        assertEquals(1, r.syncStatus.value.pendingCount)

        val report = r.syncNow()
        assertTrue(report.ok, report.message)
        assertEquals(0, r.syncStatus.value.pendingCount)
        assertTrue(server.snapshot.requests.any { it.title == "Family" })
        assertTrue(r.state.value.requests.any { it.title == "Family" })
    }

    @Test
    fun offlineQueueSurvivesRestartAndUploadsLater() = runTest {
        val server = FakeServer()
        val store = InMemoryKeyValueStore()
        val first = repo(store, server)
        first.configureServer("http://server")
        first.serverLogin("EMP101", "1111")
        first.persist()

        server.online = false
        val today = first.state.value.today
        first.submitRequest("EMP-02", RequestType.LEAVE_SICK, "Offline flu", "", today, today)
        assertFalse(first.syncNow().ok)
        assertEquals(1, first.syncStatus.value.pendingCount)
        first.persist()

        // App restarted while still offline: queue and local change are still there.
        val second = repo(store, server)
        assertEquals(1, second.syncStatus.value.pendingCount)
        assertTrue(second.state.value.requests.any { it.title == "Offline flu" })
        assertFalse(second.serverLogout()) // cannot sign out with unsynced data

        server.online = true
        assertTrue(second.syncNow().ok)
        assertEquals(0, second.syncStatus.value.pendingCount)
        assertEquals(1, server.snapshot.requests.count { it.title == "Offline flu" })
    }

    @Test
    fun csvImportOf120EmployeesSyncsInBatches() = runTest {
        val server = FakeServer().apply { loginAs = "EMP-03" } // HR admin
        val r = repo(InMemoryKeyValueStore(), server)
        r.configureServer("http://server")
        r.serverLogin("HR002", "2222")
        val csv = buildString {
            appendLine("employee_code,full_name,branch,shift,basic_salary,pin")
            for (i in 1..120) appendLine("BULK$i,Person $i,Riyadh HQ,SH-DAY,3000,${4800 + i}")
        }
        val preview = r.previewEmployeeCsv(csv, "EMP-03")!!
        assertEquals(120, preview.readyRows.size, preview.fileError)
        val (added, failed) = r.importEmployees(preview, "EMP-03")
        assertEquals(120, added)
        assertTrue(failed.isEmpty())
        // PINs never kept in local data in server mode
        assertTrue(r.state.value.employees.all { it.pinCode.isEmpty() })

        val report = r.syncNow()
        assertTrue(report.ok, report.message)
        assertEquals(listOf(50, 50, 21), server.batchSizes) // 120 employees + 1 audit entry
        assertEquals(120, server.snapshot.employees.count { it.employeeCode.startsWith("BULK") })
        assertEquals(0, r.syncStatus.value.pendingCount)
    }

    @Test
    fun demoModeNeverCallsServer() = runTest {
        val server = FakeServer()
        val r = repo(InMemoryKeyValueStore(), server)
        val today = r.state.value.today
        r.submitRequest("EMP-02", RequestType.LEAVE_SICK, "x", "", today, today)
        assertEquals(0, r.syncStatus.value.pendingCount)
        assertFalse(r.syncNow().ok)
        assertEquals(0, server.syncCalls)
    }

    @Test
    fun switchingModesKeepsDataSeparate() = runTest {
        val store = InMemoryKeyValueStore()
        val server = FakeServer()
        val r = repo(store, server)
        assertEquals(6, r.state.value.employees.size) // demo data
        r.configureServer("http://server")
        assertTrue(r.state.value.employees.isEmpty()) // nothing until login
        r.configureServer("")
        assertEquals(6, r.state.value.employees.size)
        assertEquals(null, store.getString(StorageKeys.SERVER_URL))
    }
}
