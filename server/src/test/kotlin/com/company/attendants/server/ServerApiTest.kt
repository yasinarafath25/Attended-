package com.company.attendants.server

import com.company.attendants.sync.CompanySetup
import com.company.attendants.data.repository.SnapshotJson
import com.company.attendants.domain.model.RequestType
import com.company.attendants.sync.ApiRoutes
import com.company.attendants.sync.AttendanceCommand
import com.company.attendants.sync.CommandEnvelope
import com.company.attendants.sync.EmployeeProfile
import com.company.attendants.domain.model.SalaryStructure
import com.company.attendants.sync.LoginRequest
import com.company.attendants.sync.LoginResponse
import com.company.attendants.sync.SignupRequest
import com.company.attendants.sync.SyncRequest
import com.company.attendants.sync.SyncResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ServerApiTest {

    private fun ApplicationTestBuilder.jsonClient(): HttpClient = createClient {
        install(ContentNegotiation) { json(SnapshotJson) }
    }

    private suspend fun HttpClient.login(code: String, pin: String, device: String) =
        post(ApiRoutes.LOGIN) {
            contentType(ContentType.Application.Json)
            setBody(LoginRequest(code, pin, device))
        }

    @Test
    fun loginRejectsWrongPin() = testApplication {
        application { attendantsModule(AttendanceService(InMemoryServerStore())) }
        assertEquals(HttpStatusCode.Unauthorized, jsonClient().login("EMP101", "0000", "D1").status)
    }

    @Test
    fun deviceBindingBlocksSecondPhone() = testApplication {
        application { attendantsModule(AttendanceService(InMemoryServerStore())) }
        val client = jsonClient()
        assertEquals(HttpStatusCode.OK, client.login("EMP101", "1111", "PHONE-A").status)
        assertEquals(HttpStatusCode.Forbidden, client.login("EMP101", "1111", "PHONE-B").status)
    }

    @Test
    fun employeeSyncIsFilteredAndPinsHidden() = testApplication {
        application { attendantsModule(AttendanceService(InMemoryServerStore())) }
        val client = jsonClient()
        val login: LoginResponse = client.login("EMP101", "1111", "PHONE-A").body()
        assertEquals(listOf("EMP-02"), login.snapshot.employees.map { it.id })
        assertEquals("", login.snapshot.employees.single().pinCode)
        assertEquals(HttpStatusCode.Unauthorized, client.get(ApiRoutes.SYNC).status)
    }

    @Test
    fun commandsSyncBetweenEmployeeAndAdminAndAreIdempotent() = testApplication {
        application { attendantsModule(AttendanceService(InMemoryServerStore())) }
        val client = jsonClient()
        val emp: LoginResponse = client.login("EMP101", "1111", "PHONE-A").body()
        val day = emp.snapshot.today
        val submit = CommandEnvelope(
            id = "cmd-1", actorId = "EMP-02", date = day, timestampLabel = "$day 10:00",
            command = AttendanceCommand.SubmitRequest("EMP-02", RequestType.LEAVE_SICK, "Flu", "Fever", day, day)
        )
        val push = suspend {
            client.post(ApiRoutes.SYNC) {
                bearerAuth(emp.token)
                contentType(ContentType.Application.Json)
                setBody(SyncRequest(listOf(submit)))
            }.body<SyncResponse>()
        }
        val first = push()
        assertTrue(first.results.single().ok, first.results.single().message)
        push() // retry after a flaky network must not duplicate
        val mine = client.get(ApiRoutes.SYNC) { bearerAuth(emp.token) }.body<SyncResponse>()
        assertEquals(1, mine.snapshot.requests.count { it.id == "REQ-cmd-1" })

        // Admin on another phone sees it and can approve.
        val admin: LoginResponse = client.login("ADM001", "1234", "PHONE-ADMIN").body()
        assertTrue(admin.snapshot.requests.any { it.id == "REQ-cmd-1" })
    }

    @Test
    fun employeeCannotRunAdminCommandsOrSpoofActor() = testApplication {
        application { attendantsModule(AttendanceService(InMemoryServerStore())) }
        val client = jsonClient()
        val emp: LoginResponse = client.login("EMP101", "1111", "PHONE-A").body()
        val day = emp.snapshot.today
        val res: SyncResponse = client.post(ApiRoutes.SYNC) {
            bearerAuth(emp.token)
            contentType(ContentType.Application.Json)
            setBody(SyncRequest(listOf(
                CommandEnvelope("x1", actorId = "EMP-01", date = day, timestampLabel = "", command = AttendanceCommand.ResetDevice("EMP-03"))
            )))
        }.body()
        assertFalse(res.results.single().ok)
    }

    @Test
    fun hrAddsEmployeeWhoCanSignInAndDeactivationBlocksAccess() = testApplication {
        val store = InMemoryServerStore()
        application { attendantsModule(AttendanceService(store)) }
        val client = jsonClient()
        val hr: LoginResponse = client.login("HR002", "2222", "PHONE-HR").body()
        val day = hr.snapshot.today
        val profile = EmployeeProfile(
            employeeCode = "EMP300", fullName = "New Hire", branchId = "BR-RUH", shiftId = "SH-DAY",
            joiningDate = day, salaryStructure = SalaryStructure(3000.0)
        )
        suspend fun hrSync(vararg cmds: CommandEnvelope): SyncResponse = client.post(ApiRoutes.SYNC) {
            bearerAuth(hr.token)
            contentType(ContentType.Application.Json)
            setBody(SyncRequest(cmds.toList()))
        }.body()

        val created = hrSync(CommandEnvelope("new-1", "EMP-03", day, "", AttendanceCommand.CreateEmployee(profile, "5831")))
        assertTrue(created.results.single().ok, created.results.single().message)
        // PIN never stored in plain text, never sent back.
        assertTrue(store.load()!!.snapshot.employees.first { it.employeeCode == "EMP300" }.pinCode.startsWith("pbkdf2$"))
        assertEquals("", created.snapshot.employees.first { it.employeeCode == "EMP300" }.pinCode)

        val weak = hrSync(CommandEnvelope("new-2", "EMP-03", day, "", AttendanceCommand.SetEmployeePin("EMP-new-1", "0000")))
        assertFalse(weak.results.single().ok)

        val newbie: LoginResponse = client.login("EMP300", "5831", "PHONE-NEW").body()
        assertEquals("EMP-new-1", newbie.employeeId)

        hrSync(CommandEnvelope("new-3", "EMP-03", day, "", AttendanceCommand.SetEmployeeActive("EMP-new-1", false)))
        assertEquals(HttpStatusCode.Unauthorized, client.get(ApiRoutes.SYNC) { bearerAuth(newbie.token) }.status)
        assertEquals(HttpStatusCode.Forbidden, client.login("EMP300", "5831", "PHONE-NEW").status)
    }

    @Test
    fun emptyCompanySetupCreatesOnlyTheAdmin() = testApplication {
        val setup = CompanySetup.fromEnvironment(mapOf(
            "ADMIN_PIN" to "9274", "COMPANY_NAME" to "Karim Traders", "ADMIN_CODE" to "boss",
            "BRANCH_NAME" to "Main Shop", "BRANCH_LAT" to "24.86", "BRANCH_LNG" to "92.36", "CURRENCY" to "BDT", "WEEKLY_OFF" to "fri,sat"
        ))!!
        val store = InMemoryServerStore()
        val service = AttendanceService(store, setup)
        assertEquals("created-empty", service.startMode)
        application { attendantsModule(service) }
        val client = jsonClient()
        assertEquals(HttpStatusCode.Unauthorized, client.login("ADM001", "1234", "P1").status) // no demo users
        val admin: LoginResponse = client.login("BOSS", "9274", "P1").body()
        val snap = admin.snapshot
        assertEquals("Karim Traders", snap.companyName)
        assertEquals(1, snap.employees.size)
        assertEquals(listOf("Main Shop"), snap.branches.map { it.name })
        assertEquals(1, snap.shifts.size)
        assertTrue(snap.attendanceRecords.isEmpty() && snap.requests.isEmpty())
        assertTrue(store.load()!!.snapshot.employees.single().pinCode.startsWith("pbkdf2$"))

        // Restart with different setup values: existing data wins.
        val again = AttendanceService(store, setup.copy(companyName = "Other"))
        assertEquals("loaded", again.startMode)
    }

    @Test
    fun oversizedSyncIsRejected() = testApplication {
        application { attendantsModule(AttendanceService(InMemoryServerStore())) }
        val client = jsonClient()
        val hr: LoginResponse = client.login("HR002", "2222", "PHONE-HR").body()
        val day = hr.snapshot.today
        val many = (1..201).map {
            CommandEnvelope("big-$it", "EMP-03", day, "", AttendanceCommand.RecordAudit("X", "Y", "Z"))
        }
        val res = client.post(ApiRoutes.SYNC) {
            bearerAuth(hr.token)
            contentType(ContentType.Application.Json)
            setBody(SyncRequest(many))
        }
        assertEquals(HttpStatusCode.PayloadTooLarge, res.status)
    }

    @Test
    fun invalidSetupIsRefused() {
        val bad = CompanySetup.fromEnvironment(mapOf("ADMIN_PIN" to "1111", "COMPANY_NAME" to ""))!!
        assertEquals(2, bad.problems().size)
        assertTrue(runCatching { AttendanceService(InMemoryServerStore(), bad) }.isFailure)
        assertEquals(null, CompanySetup.fromEnvironment(emptyMap()))
    }

    @Test
    fun stateSurvivesServerRestartAndPinsAreHashedOnDisk() {
        val file = File.createTempFile("attendants", ".json").apply { delete(); deleteOnExit() }
        AttendanceService(FileServerStore(file))
        val text = file.readText()
        assertFalse(text.contains("\"pinCode\":\"1111\""))
        assertTrue(text.contains("pbkdf2$"))
        testApplication {
            application { attendantsModule(AttendanceService(FileServerStore(file))) }
            assertEquals(HttpStatusCode.OK, jsonClient().login("EMP101", "1111", "PHONE-A").status)
        }
    }

    @Test
    fun companySignupFromTheAppWorksOnceWithTheSetupCode() = testApplication {
        val service = AttendanceService(InMemoryServerStore(), signupCode = "ABCD2345")
        application { attendantsModule(service) }
        val client = jsonClient()
        assertTrue(service.needsSignup)
        fun req(code: String, company: String = "9 Star BD") =
            SignupRequest(company, "Yasin", "admin", "482913", "PHONE-OWNER", setupCode = code, currency = "BDT")
        suspend fun signup(r: SignupRequest) = client.post(ApiRoutes.SIGNUP) { contentType(ContentType.Application.Json); setBody(r) }

        // Nobody can sign in before the company exists.
        assertEquals(HttpStatusCode.Conflict, client.post(ApiRoutes.LOGIN) {
            contentType(ContentType.Application.Json); setBody(LoginRequest("ADMIN", "482913", "PHONE-OWNER"))
        }.status)
        assertEquals(HttpStatusCode.Forbidden, signup(req("WRONG000")).status)
        assertEquals(HttpStatusCode.BadRequest, signup(req("ABCD2345", company = " ")).status)

        val ok = signup(req("ABCD2345"))
        assertEquals(HttpStatusCode.OK, ok.status)
        val res: LoginResponse = ok.body()
        assertEquals("9 Star BD", res.snapshot.companyName)
        val admin = res.snapshot.employees.single()
        assertEquals("ADMIN", admin.employeeCode)
        assertEquals(com.company.attendants.domain.model.UserRole.SUPER_ADMIN, admin.role)
        assertFalse(service.needsSignup)

        // Second sign-up is refused; normal sign-in works.
        assertEquals(HttpStatusCode.Conflict, signup(req("ABCD2345", company = "Other")).status)
        assertEquals(HttpStatusCode.OK, client.post(ApiRoutes.LOGIN) {
            contentType(ContentType.Application.Json); setBody(LoginRequest("ADMIN", "482913", "PHONE-OWNER"))
        }.status)
    }
}
