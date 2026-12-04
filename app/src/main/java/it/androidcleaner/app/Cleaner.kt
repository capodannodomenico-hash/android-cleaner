package it.androidcleaner.app

import java.io.File
import java.nio.file.Files

/** Eliminazione sicura: solo dentro la memoria condivisa e mai nella cartella Android/. */
object Cleaner {
    class Result(val deleted: Int, val freed: Long, val failed: Int, val paths: List<String>)

    // Dentro Android/ è consentito solo ciò che sta nelle cartelle media di WhatsApp
    private val allowedInAndroid = listOf("media/com.whatsapp", "media/com.whatsapp.w4b")

    fun isSafe(root: File, f: File): Boolean {
        return try {
            val rootPath = root.canonicalPath
            val p = f.canonicalPath
            val androidDir = rootPath + File.separator + "Android"
            if (!p.startsWith(rootPath + File.separator)) return false
            if (p == androidDir || p.startsWith(androidDir + File.separator)) {
                allowedInAndroid.any {
                    p.startsWith(androidDir + File.separator + it.replace("/", File.separator) + File.separator)
                }
            } else {
                true
            }
        } catch (e: Exception) {
            false
        }
    }

    /** Elimina la cartella solo se contiene esclusivamente cartelle vuote. */
    private fun deleteEmptyTree(dir: File): Boolean {
        val children = dir.listFiles() ?: return false
        for (c in children) {
            if (c.isDirectory && !Files.isSymbolicLink(c.toPath())) {
                if (!deleteEmptyTree(c)) return false
            } else {
                return false
            }
        }
        return dir.delete()
    }

    fun delete(root: File, items: List<FileItem>): Result {
        var deleted = 0
        var freed = 0L
        var failed = 0
        val paths = ArrayList<String>()
        for (item in items) {
            val f = item.file
            if (!f.exists()) continue
            if (!isSafe(root, f)) {
                failed++
                continue
            }
            val ok = if (f.isDirectory) deleteEmptyTree(f) else f.delete()
            if (ok) {
                deleted++
                freed += item.size
                paths.add(f.absolutePath)
            } else {
                failed++
            }
        }
        return Result(deleted, freed, failed, paths)
    }
}
