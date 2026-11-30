package com.company.attendants.server

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Keeps dated copies of the data file: `attendants-state-YYYYMMDD-HHmm.json` in [backupDir],
 * newest [keep] retained. Call [backupNow] on start and then periodically (see Application.kt).
 */
class BackupManager(
    private val dataFile: File,
    private val backupDir: File,
    private val keep: Int = 14,
    private val now: () -> LocalDateTime = LocalDateTime::now
) {
    private val stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")

    /** Copies the current data file. Returns the backup file, or null if there is nothing to back up. */
    @Synchronized
    fun backupNow(): File? {
        if (!dataFile.exists()) return null
        backupDir.mkdirs()
        val target = File(backupDir, "attendants-state-${now().format(stamp)}.json")
        val tmp = File(backupDir, target.name + ".tmp")
        Files.copy(dataFile.toPath(), tmp.toPath(), StandardCopyOption.REPLACE_EXISTING)
        Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        prune()
        return target
    }

    fun backups(): List<File> =
        backupDir.listFiles { f -> f.name.startsWith("attendants-state-") && f.name.endsWith(".json") }
            ?.sortedByDescending { it.name }
            .orEmpty()

    private fun prune() {
        backups().drop(keep).forEach { it.delete() }
    }
}
