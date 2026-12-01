package com.company.attendants.server

import com.company.attendants.sync.CompanySetup
import com.company.attendants.data.repository.SnapshotJson
import com.company.attendants.domain.model.Employee
import com.company.attendants.sync.ApiError
import com.company.attendants.sync.ApiRoutes
import com.company.attendants.sync.LoginRequest
import com.company.attendants.sync.SignupRequest
import com.company.attendants.sync.SyncRequest
import com.company.attendants.sync.FaceVerifyResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.server.response.respondBytes
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.plugins.forwardedheaders.XForwardedHeaders
import io.ktor.server.plugins.origin
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.serialization.SerializationException
import java.io.File

/**
 * Environment variables:
 *   PORT              (default 8080)
 *   DATA_FILE         (default server-data/attendants-state.json)
 *   BACKUP_DIR        (default: "backups" next to DATA_FILE)   BACKUP_KEEP (default 14)   BACKUP_HOURS (default 24)
 *   SESSION_IDLE_DAYS (default 30) — devices that don't sync for this long must sign in again
 *   FACE_MODELS_DIR   (default: "models" in the app folder) — OpenCV YuNet + SFace .onnx files
 *   FACE_MATCH_THRESHOLD (default 0.363; higher = stricter)   FACE_MATCHING=off — disable matching
 *   TRUST_PROXY=true  — behind Caddy/nginx: use X-Forwarded-For as the client address (login limits)
 *   REQUIRE_SETUP=true — never create the demo company; first start needs ADMIN_PIN (production)
 *
 * First start only (no data file yet) — create a real, empty company instead of the demo:
 *   ADMIN_PIN (required, 4-8 digits), COMPANY_NAME (required), ADMIN_CODE (default ADMIN),
 *   ADMIN_NAME, BRANCH_NAME, BRANCH_CITY, BRANCH_LAT, BRANCH_LNG, BRANCH_RADIUS (m),
 *   CURRENCY (SAR/AED/QAR/KWD/BDT), WEEKLY_OFF (e.g. FRI,SAT)
 */
fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    val dataFile = File(System.getenv("DATA_FILE") ?: "server-data/attendants-state.json")
    val setup = CompanySetup.fromEnvironment(System.getenv())
    // REQUIRE_SETUP=true and no ADMIN_PIN: no demo company — wait for "Create company" from the app,
    // protected by a one-time setup code (SETUP_CODE, or a random one printed below).
    val requireSetup = System.getenv("REQUIRE_SETUP").equals("true", ignoreCase = true)
    val signupCode = if (requireSetup && setup == null) {
        System.getenv("SETUP_CODE")?.trim()?.takeIf { it.length >= 6 }
            ?: (1..8).map { "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"[java.security.SecureRandom().nextInt(32)] }.joinToString("")
    } else null
    val idleDays = System.getenv("SESSION_IDLE_DAYS")?.toLongOrNull() ?: 30
    val service = AttendanceService(
        FileServerStore(dataFile), setup,
        signupCode = signupCode,
        sessionIdleMillis = idleDays * 24 * 3_600_000,
        photos = FilePhotoStore(File(dataFile.absoluteFile.parentFile, "photos")),
        faceMatcher = OpenCvFaceMatcher.fromEnvironment()
    )
    val trustProxy = System.getenv("TRUST_PROXY").equals("true", ignoreCase = true)

    val backups = BackupManager(
        dataFile = dataFile,
        backupDir = File(System.getenv("BACKUP_DIR") ?: File(dataFile.absoluteFile.parentFile, "backups").path),
        keep = System.getenv("BACKUP_KEEP")?.toIntOrNull() ?: 14
    )
    val backupHours = System.getenv("BACKUP_HOURS")?.toLongOrNull()?.coerceAtLeast(1) ?: 24
    java.util.Timer("backups", true).scheduleAtFixedRate(object : java.util.TimerTask() {
        override fun run() {
            runCatching { backups.backupNow() }
                .onSuccess { f -> if (f != null) println("Backup written: ${f.absolutePath}") }
                .onFailure { e -> System.err.println("Backup FAILED: ${e.message}") }
        }
    }, 0L, backupHours * 3_600_000)
    println("Attendants server: http://0.0.0.0:$port  (data: ${dataFile.absolutePath})")
    when (service.startMode) {
        "created-empty" -> {
            println("Created company '${setup!!.companyName}'. Sign in with ${setup.adminCode.uppercase()} and the ADMIN_PIN you set.")
            if (!setup.hasBranchLocation) {
                println("NOTE: branch location not set (BRANCH_LAT/BRANCH_LNG). Set it in the app: Team > Branches.")
            }
        }
        "created-demo" -> println("Created DEMO company (set ADMIN_PIN etc. on first start for a real empty company).")
        "awaiting-signup" -> {
            println("==================================================================")
            println(" No company yet. In the app: Management > Create company.")
            println(" SETUP CODE: $signupCode")
            println("==================================================================")
        }
        else -> if (setup != null) println("Existing data loaded; ADMIN_PIN/COMPANY_NAME setup variables are ignored.")
    }
    embeddedServer(Netty, port = port, host = "0.0.0.0") { attendantsModule(service, trustProxy) }.start(wait = true)
}

/** Largest accepted request body (a full 200-command sync is far below this). */
private const val MAX_BODY_BYTES = 5L * 1024 * 1024

fun Application.attendantsModule(
    service: AttendanceService,
    trustProxy: Boolean = false
) {
    val photos = service.photos
    if (trustProxy) install(XForwardedHeaders)
    install(CallLogging)
    install(ContentNegotiation) { json(SnapshotJson) }
    install(StatusPages) {
        exception<ApiException> { call, e ->
            call.respond(HttpStatusCode.fromValue(e.status), ApiError(e.message))
        }
        exception<SerializationException> { call, e ->
            call.respond(HttpStatusCode.BadRequest, ApiError("Malformed request: ${e.message}"))
        }
        exception<Throwable> { call, e ->
            call.application.environment.log.error("Unhandled error", e)
            call.respond(HttpStatusCode.InternalServerError, ApiError("Internal server error"))
        }
    }

    // Reject oversized bodies before reading them (StatusPages turns this into a 413 response).
    install(createApplicationPlugin("BodySizeLimit") {
        onCall { call ->
            val length = call.request.headers[HttpHeaders.ContentLength]?.toLongOrNull()
            if (length != null && length > MAX_BODY_BYTES) throw ApiException(413, "Request too large.")
        }
    })

    routing {
        get(ApiRoutes.HEALTH) { call.respond(mapOf("status" to "ok")) }

        post(ApiRoutes.LOGIN) {
            call.respond(service.login(call.receive<LoginRequest>(), call.request.origin.remoteHost))
        }

        post(ApiRoutes.SIGNUP) {
            call.respond(service.signup(call.receive<SignupRequest>(), call.request.origin.remoteHost))
        }

        post(ApiRoutes.LOGOUT) {
            call.bearerToken()?.let { service.logout(it) }
            call.respond(HttpStatusCode.NoContent)
        }

        // GET = pull latest data; POST = push queued commands then pull.
        get(ApiRoutes.SYNC) {
            call.respond(service.sync(call.requireEmployee(service), SyncRequest(), call.bearerToken()))
        }
        // Face photos: upload once (idempotent), view = HR/admins or the photo's owner.
        post("${ApiRoutes.PHOTOS}/{id}") {
            val actor = call.requireEmployee(service)
            val id = call.parameters["id"].orEmpty()
            if (!PhotoStore.isValidId(id)) throw ApiException(400, "Invalid photo id.")
            val bytes = call.receive<ByteArray>()
            if (bytes.size > PhotoStore.MAX_BYTES) throw ApiException(413, "Photo too large.")
            if (!PhotoStore.looksLikeJpeg(bytes)) throw ApiException(400, "Photo must be a JPEG image.")
            photos.put(id, actor.id, bytes)
            call.respond(HttpStatusCode.NoContent)
        }
        get("${ApiRoutes.PHOTOS}/{id}") {
            val actor = call.requireEmployee(service)
            val id = call.parameters["id"].orEmpty()
            val bytes = photos.get(id) ?: throw ApiException(404, "Photo not found.")
            if (!actor.role.hasAdminAccess && photos.owner(id) != actor.id) throw ApiException(403, "Not allowed.")
            call.respondBytes(bytes, ContentType.Image.JPEG)
        }

        // HR: check that a reference photo has exactly one clear face (before saving it).
        post(ApiRoutes.FACE_CHECK) {
            val actor = call.requireEmployee(service)
            if (!actor.role.hasAdminAccess) throw ApiException(403, "Not allowed.")
            call.respond(service.checkFacePhoto(call.receiveJpeg()))
        }
        // Employee: instant "does my live photo match my HR photo?" (the check-in itself is checked again at sync).
        post(ApiRoutes.FACE_VERIFY) {
            val actor = call.requireEmployee(service)
            val result: FaceVerifyResponse = service.verifyFace(actor, call.receiveJpeg())
            call.respond(result)
        }

        post(ApiRoutes.SYNC) {
            val actor = call.requireEmployee(service)
            call.respond(service.sync(actor, call.receive<SyncRequest>(), call.bearerToken()))
        }
    }
}

private suspend fun ApplicationCall.receiveJpeg(): ByteArray {
    val bytes = receive<ByteArray>()
    if (bytes.size > PhotoStore.MAX_BYTES) throw ApiException(413, "Photo too large.")
    if (!PhotoStore.looksLikeJpeg(bytes)) throw ApiException(400, "Photo must be a JPEG image.")
    return bytes
}

private fun ApplicationCall.bearerToken(): String? =
    request.headers["Authorization"]?.takeIf { it.startsWith("Bearer ", ignoreCase = true) }?.substring(7)?.trim()

private suspend fun ApplicationCall.requireEmployee(service: AttendanceService): Employee {
    val token = bearerToken() ?: throw ApiException(401, "Missing session token.")
    return service.authenticate(token) ?: throw ApiException(401, "Session expired. Please sign in again.")
}
