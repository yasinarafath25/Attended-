package com.company.attendants.data.remote

import com.company.attendants.data.repository.SnapshotJson
import com.company.attendants.sync.ApiError
import com.company.attendants.sync.ApiRoutes
import com.company.attendants.sync.CommandEnvelope
import com.company.attendants.sync.FaceCheckResponse
import com.company.attendants.sync.FaceVerifyResponse
import com.company.attendants.sync.LoginRequest
import com.company.attendants.sync.LoginResponse
import com.company.attendants.sync.SignupRequest
import com.company.attendants.sync.SyncRequest
import com.company.attendants.sync.SyncResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json

/** Server said no (wrong PIN, device blocked, session expired...). [status] is the HTTP code. */
class ApiFailure(val status: Int, override val message: String) : Exception(message)

/** Talks to the Ktor server in /server. Network errors surface as regular exceptions. */
class AttendanceApiClient(
    baseUrl: String,
    private val http: HttpClient = defaultHttpClient()
) {
    private val base = baseUrl.trim().trimEnd('/')

    suspend fun login(identifier: String, pin: String, deviceId: String): LoginResponse =
        http.post(base + ApiRoutes.LOGIN) {
            contentType(ContentType.Application.Json)
            setBody(LoginRequest(identifier, pin, deviceId))
        }.orThrow().body()

    suspend fun signup(request: SignupRequest): LoginResponse =
        http.post(base + ApiRoutes.SIGNUP) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.orThrow().body()

    suspend fun sync(token: String, commands: List<CommandEnvelope>): SyncResponse =
        http.post(base + ApiRoutes.SYNC) {
            bearerAuth(token)
            contentType(ContentType.Application.Json)
            setBody(SyncRequest(commands))
        }.orThrow().body()

    suspend fun uploadPhoto(token: String, id: String, jpeg: ByteArray) {
        http.post("$base${ApiRoutes.PHOTOS}/$id") {
            bearerAuth(token)
            contentType(ContentType.Image.JPEG)
            setBody(jpeg)
        }.orThrow()
    }

    /** Returns the photo, or null if the server doesn't have it / it isn't ours to see. */
    suspend fun downloadPhoto(token: String, id: String): ByteArray? {
        val res = http.get("$base${ApiRoutes.PHOTOS}/$id") { bearerAuth(token) }
        return if (res.status.isSuccess()) res.body<ByteArray>() else null
    }

    /** HR: does this photo have exactly one clear face? */
    suspend fun checkFace(token: String, jpeg: ByteArray): FaceCheckResponse =
        http.post(base + ApiRoutes.FACE_CHECK) {
            bearerAuth(token)
            contentType(ContentType.Image.JPEG)
            setBody(jpeg)
        }.orThrow().body()

    /** Employee: does this live photo match my HR photo? */
    suspend fun verifyFace(token: String, jpeg: ByteArray): FaceVerifyResponse =
        http.post(base + ApiRoutes.FACE_VERIFY) {
            bearerAuth(token)
            contentType(ContentType.Image.JPEG)
            setBody(jpeg)
        }.orThrow().body()

    suspend fun logout(token: String) {
        runCatching { http.post(base + ApiRoutes.LOGOUT) { bearerAuth(token) } }
    }

    private suspend fun HttpResponse.orThrow(): HttpResponse {
        if (status.isSuccess()) return this
        val text = runCatching { bodyAsText() }.getOrDefault("")
        val msg = runCatching { SnapshotJson.decodeFromString(ApiError.serializer(), text).message }
            .getOrElse { "Server error ${status.value}" }
        throw ApiFailure(status.value, msg)
    }

    companion object {
        fun defaultHttpClient() = HttpClient {
            expectSuccess = false
            install(ContentNegotiation) { json(SnapshotJson) }
            install(HttpTimeout) {
                connectTimeoutMillis = 10_000
                requestTimeoutMillis = 30_000
            }
        }
    }
}
