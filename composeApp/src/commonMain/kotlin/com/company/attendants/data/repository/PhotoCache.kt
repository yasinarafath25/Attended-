package com.company.attendants.data.repository

import com.company.attendants.core.storage.KeyValueStore
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * Small on-device photo store (check-in selfies, downloaded reference photos for HR review).
 * Photos waiting for upload are never evicted; other cached photos are trimmed to [maxCached].
 */
@OptIn(ExperimentalEncodingApi::class)
class PhotoCache(
    private val store: KeyValueStore,
    private val maxCached: Int = 60
) {
    private fun key(id: String) = "attendants.photo.$id"

    private fun readList(k: String): List<String> =
        store.getString(k)?.split(',')?.filter { it.isNotBlank() } ?: emptyList()

    private fun writeList(k: String, ids: List<String>) = store.putString(k, ids.joinToString(","))

    val pendingUploads: List<String> get() = readList(PENDING)

    fun get(id: String): ByteArray? = store.getString(key(id))?.let { runCatching { Base64.decode(it) }.getOrNull() }

    fun contains(id: String) = store.getString(key(id)) != null

    /** Stores a photo; [needsUpload] queues it for the server. */
    fun put(id: String, bytes: ByteArray, needsUpload: Boolean) {
        store.putString(key(id), Base64.encode(bytes))
        if (needsUpload) writeList(PENDING, (pendingUploads - id) + id)
        val index = (readList(INDEX) - id) + id
        val pending = pendingUploads.toSet()
        val evict = index.filter { it !in pending }.dropLast(maxCached)
        evict.forEach { store.remove(key(it)) }
        writeList(INDEX, index - evict.toSet())
    }

    fun markUploaded(id: String) = writeList(PENDING, pendingUploads - id)

    private companion object {
        const val INDEX = "attendants.photo.index"
        const val PENDING = "attendants.photo.pending"
    }
}
