package com.company.attendants.server

import com.company.attendants.data.repository.SnapshotJson
import com.company.attendants.data.seed.DemoSeedData
import com.company.attendants.sync.ApiRoutes
import com.company.attendants.sync.AttendanceCommand
import com.company.attendants.sync.CommandEnvelope
import com.company.attendants.sync.LoginRequest
import com.company.attendants.sync.LoginResponse
import com.company.attendants.sync.SyncRequest
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import java.io.File
import java.nio.file.Files
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class FakeClock(var millis: Long = 1_800_000_000_000) : Clock {
    override fun now(): Instant = Instant.fromEpochMilliseconds(millis)
    fun advanceHours(h: Long) { millis += h * 3_600_000 }
}

class ServerSecurityTest {

    private fun ApplicationTestBuilder.jsonClient(): HttpClient = createClient {
        install(ContentNegotiation) { json(SnapshotJson) }
    }

    private suspend fun HttpClient.login(code: String, pin: String, device: String, ip: String? = null) =
        post(ApiRoutes.LOGIN) {
            contentType(ContentType.Application.Json)
            ip?.let { header("X-Forwarded-For", it) }
            setBody(LoginRequest(code, pin, device))
        }

    @Test
    fun wrongPinsLockTheAccountAndLockGrows() {
        val clock = FakeClock()
        val throttle = LoginThrottle({ clock.millis })
        repeat(5) { throttle.recordFailure("EMP101", "1.1.1.1") }
        val first = runCatching { throttle.check("emp101", "2.2.2.2") }.exceptionOrNull() as ApiException
        assertEquals(429, first.status)
        assertTrue(first.message.contains("15 minute"))
        clock.millis += 15 * 60_000 + 1
        throttle.check("EMP101", "2.2.2.2") // unlocked again
        repeat(5) { throttle.recordFailure("EMP101", "3.3.3.3") }
        val second = runCatching { throttle.check("EMP101", "4.4.4.4") }.exceptionOrNull() as ApiException
        assertTrue(second.message.contains("30 minute"), second.message) // doubled
        throttle.recordSuccess("EMP101")
        throttle.check("EMP101", "4.4.4.4")
    }

    @Test
    fun oneAddressCannotTryManyAccounts() {
        val throttle = LoginThrottle(maxFailuresPerAddress = 10)
        repeat(10) { throttle.recordFailure("USER$it", "6.6.6.6") }
        assertEquals(429, (runCatching { throttle.check("SOMEONE", "6.6.6.6") }.exceptionOrNull() as ApiException).status)
        throttle.check("SOMEONE", "7.7.7.7") // other addresses unaffected
    }

    @Test
    fun loginEndpointLocksAfterFiveWrongPinsEvenWithRightPinAfterwards() = testApplication {
        application { attendantsModule(AttendanceService(InMemoryServerStore()), trustProxy = true) }
        val client = jsonClient()
        repeat(5) { assertEquals(HttpStatusCode.Unauthorized, client.login("EMP101", "0000", "P1", "9.9.9.9").status) }
        assertEquals(HttpStatusCode.TooManyRequests, client.login("EMP101", "1111", "P1", "9.9.9.9").status)
        assertEquals(HttpStatusCode.OK, client.login("HR002", "2222", "P2", "8.8.8.8").status) // other accounts fine
    }

    @Test
    fun idleSessionsExpire() = runBlocking {
        val clock = FakeClock()
        val service = AttendanceService(InMemoryServerStore(), clock = clock, sessionIdleMillis = 48 * 3_600_000L)
        val token = service.login(LoginRequest("EMP101", "1111", "P1")).token
        clock.advanceHours(47)
        assertNotNull(service.authenticate(token)) // still alive; refreshes last-seen
        clock.advanceHours(47)
        assertNotNull(service.authenticate(token)) // 47h since last use
        clock.advanceHours(49)
        assertNull(service.authenticate(token)) // idle too long
        assertEquals(0, service.sessionCount("EMP-02"))
    }

    @Test
    fun pinChangeAndDeviceResetSignOutOtherDevices() = testApplication {
        val service = AttendanceService(InMemoryServerStore())
        application { attendantsModule(service) }
        val client = jsonClient()
        val emp: LoginResponse = client.login("EMP101", "1111", "PHONE-A").body()
        val hr: LoginResponse = client.login("HR002", "2222", "PHONE-HR").body()
        val day = hr.snapshot.today
        suspend fun hrSync(vararg c: AttendanceCommand) = client.post(ApiRoutes.SYNC) {
            bearerAuth(hr.token)
            contentType(ContentType.Application.Json)
            setBody(SyncRequest(c.mapIndexed { i, cmd -> CommandEnvelope("sec-${cmd.hashCode()}-$i", "EMP-03", day, "", cmd) }))
        }
        assertEquals(HttpStatusCode.OK, client.get(ApiRoutes.SYNC) { bearerAuth(emp.token) }.status)
        hrSync(AttendanceCommand.ResetDevice("EMP-02"))
        assertEquals(HttpStatusCode.Unauthorized, client.get(ApiRoutes.SYNC) { bearerAuth(emp.token) }.status)

        // New phone signs in, then HR resets the PIN: that phone is signed out, HR stays signed in.
        val again: LoginResponse = client.login("EMP101", "1111", "PHONE-B").body()
        hrSync(AttendanceCommand.SetEmployeePin("EMP-02", "4821"))
        assertEquals(HttpStatusCode.Unauthorized, client.get(ApiRoutes.SYNC) { bearerAuth(again.token) }.status)
        assertEquals(HttpStatusCode.OK, client.get(ApiRoutes.SYNC) { bearerAuth(hr.token) }.status)
        assertEquals(HttpStatusCode.OK, client.login("EMP101", "4821", "PHONE-B").status)
    }

    @Test
    fun tokensAreHashedOnDiskAndOldFilesAreUpgraded() = runBlocking {
        val file = File.createTempFile("attendants-sec", ".json").apply { delete(); deleteOnExit() }
        val service = AttendanceService(FileServerStore(file))
        val token = service.login(LoginRequest("EMP101", "1111", "P1")).token
        assertFalse(file.readText().contains(token))

        // A v1 file with a plain token keeps working after upgrade, and the token disappears from disk.
        val legacyToken = "legacy-token-123"
        val legacy = ServerState(snapshot = DemoSeedData.create(kotlinx.datetime.LocalDate(2026, 12, 1)), sessions = mapOf(legacyToken to "EMP-01"))
        FileServerStore(file).save(legacy)
        val upgraded = AttendanceService(FileServerStore(file))
        assertEquals("EMP-01", upgraded.authenticate(legacyToken)?.id)
        assertFalse(file.readText().contains(legacyToken))
    }

    @Test
    fun facePhotosUploadOnceAndOnlyOwnerOrHrCanView() = testApplication {
        val photos = InMemoryPhotoStore()
        application { attendantsModule(AttendanceService(InMemoryServerStore(), photos = photos)) }
        val client = jsonClient()
        val emp: LoginResponse = client.login("EMP101", "1111", "PHONE-A").body()
        val other: LoginResponse = client.login("EMP102", "4444", "PHONE-C").body()
        val hr: LoginResponse = client.login("HR002", "2222", "PHONE-HR").body()
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0x01, 0x02)

        suspend fun upload(token: String, id: String, body: ByteArray) = client.post("${ApiRoutes.PHOTOS}/$id") {
            bearerAuth(token)
            contentType(ContentType.Image.JPEG)
            setBody(body)
        }.status

        assertEquals(HttpStatusCode.NoContent, upload(emp.token, "PH-abc123", jpeg))
        assertEquals(HttpStatusCode.NoContent, upload(emp.token, "PH-abc123", jpeg)) // retry is fine
        assertEquals(HttpStatusCode.BadRequest, upload(emp.token, "PH-bad", byteArrayOf(1, 2, 3, 4)))
        assertTrue(upload(emp.token, "../../etc", jpeg).value >= 400) // path tricks never reach storage
        assertEquals(HttpStatusCode.Unauthorized, client.post("${ApiRoutes.PHOTOS}/PH-xyz999") { setBody(jpeg) }.status)

        assertEquals(HttpStatusCode.OK, client.get("${ApiRoutes.PHOTOS}/PH-abc123") { bearerAuth(emp.token) }.status)
        assertEquals(HttpStatusCode.OK, client.get("${ApiRoutes.PHOTOS}/PH-abc123") { bearerAuth(hr.token) }.status)
        assertEquals(HttpStatusCode.Forbidden, client.get("${ApiRoutes.PHOTOS}/PH-abc123") { bearerAuth(other.token) }.status)
        assertEquals(HttpStatusCode.NotFound, client.get("${ApiRoutes.PHOTOS}/PH-none01") { bearerAuth(hr.token) }.status)
    }

    @Test
    fun backupsAreRotated() {
        val dir = Files.createTempDirectory("attendants-bk").toFile().apply { deleteOnExit() }
        val data = File(dir, "state.json").apply { writeText("{}") }
        var t = LocalDateTime.of(2026, 12, 1, 0, 0)
        val backups = BackupManager(data, File(dir, "backups"), keep = 3, now = { t })
        repeat(5) {
            assertNotNull(backups.backupNow())
            t = t.plusDays(1)
        }
        val names = backups.backups().map { it.name }
        assertEquals(3, names.size)
        assertEquals("attendants-state-20261205-0000.json", names.first())
    }
}
