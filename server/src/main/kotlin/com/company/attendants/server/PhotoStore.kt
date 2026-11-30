package com.company.attendants.server

import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Face photos (check-in selfies, reference photos). Kept as files, not in the JSON state. */
interface PhotoStore {
    /** Saves the photo once (re-uploads of the same id are ignored). */
    fun put(id: String, ownerEmployeeId: String, bytes: ByteArray)
    fun get(id: String): ByteArray?
    fun owner(id: String): String?

    companion object {
        const val MAX_BYTES = 512 * 1024
        private val ID = Regex("^PH-[A-Za-z0-9]{4,64}$")
        fun isValidId(id: String) = ID.matches(id)

        /** JPEG files start with FF D8 FF. */
        fun looksLikeJpeg(bytes: ByteArray) =
            bytes.size > 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
    }
}

class FilePhotoStore(private val dir: File) : PhotoStore {
    override fun put(id: String, ownerEmployeeId: String, bytes: ByteArray) {
        require(PhotoStore.isValidId(id))
        dir.mkdirs()
        val img = File(dir, "$id.jpg")
        if (img.exists()) return
        File(dir, "$id.owner").writeText(ownerEmployeeId)
        val tmp = File(dir, "$id.tmp")
        tmp.writeBytes(bytes)
        tmp.renameTo(img)
    }

    override fun get(id: String): ByteArray? =
        if (!PhotoStore.isValidId(id)) null else File(dir, "$id.jpg").takeIf { it.exists() }?.readBytes()

    override fun owner(id: String): String? =
        if (!PhotoStore.isValidId(id)) null else File(dir, "$id.owner").takeIf { it.exists() }?.readText()
}

class InMemoryPhotoStore : PhotoStore {
    private val photos = ConcurrentHashMap<String, Pair<String, ByteArray>>()
    override fun put(id: String, ownerEmployeeId: String, bytes: ByteArray) {
        photos.putIfAbsent(id, ownerEmployeeId to bytes)
    }
    override fun get(id: String) = photos[id]?.second
    override fun owner(id: String) = photos[id]?.first
}
