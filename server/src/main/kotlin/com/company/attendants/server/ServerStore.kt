package com.company.attendants.server

import com.company.attendants.data.repository.AttendanceStateSnapshot
import com.company.attendants.data.repository.SnapshotJson
import kotlinx.serialization.Serializable
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Everything the server keeps. */
@Serializable
data class ServerState(
    val snapshot: AttendanceStateSnapshot,
    /** Recently applied command ids, so a retried sync never applies a command twice. */
    val appliedCommandIds: List<String> = emptyList(),
    /** Legacy (v1) plain token -> employee id. Migrated into [sessionRecords] on load; always empty after that. */
    val sessions: Map<String, String> = emptyMap(),
    /** SHA-256(token) -> session. Tokens themselves are never stored, so a leaked data file can't be used to log in. */
    val sessionRecords: Map<String, SessionRecord> = emptyMap(),
    /** No company yet: waiting for the first "create company" sign-up from the app. */
    val setupPending: Boolean = false
)

@Serializable
data class SessionRecord(
    val employeeId: String,
    val deviceId: String = "",
    val createdAtMillis: Long,
    val lastSeenMillis: Long
)

/** Storage abstraction; swap [FileServerStore] for a database-backed store later. */
interface ServerStore {
    fun load(): ServerState?
    fun save(state: ServerState)
}

/** Stores the whole state as one JSON file, written atomically (temp file + move). */
class FileServerStore(private val file: File) : ServerStore {
    override fun load(): ServerState? {
        if (!file.exists()) return null
        return SnapshotJson.decodeFromString(ServerState.serializer(), file.readText(Charsets.UTF_8))
    }

    override fun save(state: ServerState) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(SnapshotJson.encodeToString(ServerState.serializer(), state), Charsets.UTF_8)
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }
}

class InMemoryServerStore : ServerStore {
    @Volatile private var state: ServerState? = null
    override fun load() = state
    override fun save(state: ServerState) {
        this.state = state
    }
}
