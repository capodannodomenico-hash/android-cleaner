package it.androidcleaner.app

import java.io.File
import java.io.FileInputStream
import java.nio.file.Files
import java.security.MessageDigest
import java.util.Locale

/**
 * Cerca nella memoria condivisa: file temporanei, miniature, cartelle vuote,
 * APK, duplicati e file grandi. Non elimina nulla.
 */
class StorageScanner(
    private val root: File,
    private val largeThreshold: Long = 100L * 1024 * 1024,
    private val minDuplicateSize: Long = 50L * 1024,
    private val onProgress: (String) -> Unit,
    private val isCancelled: () -> Boolean
) {
    private val protectedNames = setOf(
        "dcim", "download", "pictures", "music", "movies", "documents",
        "alarms", "notifications", "podcasts", "ringtones", "audiobooks", "recordings"
    )
    private val tempEndings = listOf(".tmp", ".temp", ".log", ".cache")
    private val tempNames = setOf("thumbs.db", ".ds_store")

    private val thumbs = mutableListOf<FileItem>()
    private val temps = mutableListOf<FileItem>()
    private val apks = mutableListOf<FileItem>()
    private val large = mutableListOf<FileItem>()
    private val bySize = HashMap<Long, MutableList<File>>()
    private var scanned = 0

    fun scan(): List<Category> {
        onProgress("Cerco le cartelle vuote…")
        val emptyDirs = mutableListOf<File>()
        visitEmpty(root, emptyDirs, 0)
        if (isCancelled()) return emptyList()

        walk(root, 0)
        if (isCancelled()) return emptyList()

        val dups = findDuplicates()
        if (isCancelled()) return emptyList()

        val result = mutableListOf<Category>()
        fun add(key: String, title: String, desc: String, items: List<FileItem>, checked: Boolean) {
            if (items.isEmpty()) return
            items.forEach { it.checked = checked }
            result.add(Category(key, title, desc, items.sortedByDescending { it.size }.toMutableList()))
        }
        add("temp", "File temporanei e log", "File .tmp, .log, .cache e simili.", temps, true)
        add("thumbs", "Miniature", "Anteprime delle immagini: Android le ricrea quando servono.", thumbs, true)
        add("empty", "Cartelle vuote", "Cartelle senza alcun file.", emptyDirs.map { FileItem(it, 0L) }, true)
        add("apk", "Pacchetti APK", "Installer scaricati: elimina quelli che non ti servono più.", apks, false)
        add("dups", "File duplicati", "Di ogni file uguale resta la copia più vecchia.", dups, false)
        add("large", "File grandi (oltre 100 MB)", "Controlla con attenzione prima di eliminare.", large, false)
        return result
    }

    private fun isAndroidDir(f: File): Boolean =
        f.parentFile == root && f.name.equals("Android", ignoreCase = true)

    private fun isProtected(dir: File): Boolean =
        dir == root || (dir.parentFile == root && dir.name.lowercase(Locale.ROOT) in protectedNames)

    /** true se la cartella contiene solo cartelle vuote (a qualsiasi livello). */
    private fun visitEmpty(dir: File, out: MutableList<File>, depth: Int): Boolean {
        if (isCancelled() || depth > 40) return false
        val children = dir.listFiles() ?: return false
        if (children.isEmpty()) return !isProtected(dir)
        var allEmpty = true
        val emptyKids = ArrayList<File>()
        for (c in children) {
            if (isCancelled()) return false
            val realDir = c.isDirectory && !Files.isSymbolicLink(c.toPath())
            if (realDir && !isAndroidDir(c)) {
                if (visitEmpty(c, out, depth + 1)) emptyKids.add(c) else allEmpty = false
            } else {
                allEmpty = false
            }
        }
        if (allEmpty && !isProtected(dir)) return true
        out.addAll(emptyKids)
        return false
    }

    private fun walk(dir: File, depth: Int) {
        if (isCancelled() || depth > 40) return
        val children = dir.listFiles() ?: return
        for (c in children) {
            if (isCancelled()) return
            if (Files.isSymbolicLink(c.toPath())) continue
            if (c.isDirectory) {
                if (!isAndroidDir(c)) walk(c, depth + 1)
            } else {
                classify(c)
            }
        }
    }

    private fun classify(f: File) {
        scanned++
        if (scanned % 300 == 0) onProgress("Analizzo i file… ($scanned)")
        val size = f.length()
        val name = f.name.lowercase(Locale.ROOT)
        val parentName = f.parentFile?.name?.lowercase(Locale.ROOT) ?: ""
        val isThumb = parentName == ".thumbnails" || parentName == ".thumbcache" || name.startsWith(".thumbdata")
        when {
            isThumb -> thumbs.add(FileItem(f, size))
            name.endsWith(".apk") -> apks.add(FileItem(f, size))
            name in tempNames || name.endsWith("~") || tempEndings.any { name.endsWith(it) } ->
                temps.add(FileItem(f, size))
        }
        if (size >= largeThreshold) large.add(FileItem(f, size))
        if (size >= minDuplicateSize && !isThumb) {
            bySize.getOrPut(size) { mutableListOf() }.add(f)
        }
    }

    private fun hashFile(f: File, limit: Long): String {
        return try {
            val md = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(64 * 1024)
            var remaining = if (limit > 0) limit else Long.MAX_VALUE
            FileInputStream(f).use { input ->
                while (remaining > 0) {
                    if (isCancelled()) return ""
                    val n = input.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
                    if (n <= 0) break
                    md.update(buf, 0, n)
                    remaining -= n
                }
            }
            md.digest().joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            ""
        }
    }

    private fun findDuplicates(): List<FileItem> {
        val out = mutableListOf<FileItem>()
        val groups = bySize.values.filter { it.size > 1 }
        var done = 0
        for (group in groups) {
            if (isCancelled()) return out
            done++
            if (done % 20 == 0) onProgress("Confronto i duplicati… ($done/${groups.size})")
            val partial = group.groupBy { hashFile(it, 1L shl 20) }.filterKeys { it.isNotEmpty() }
            for (pg in partial.values) {
                if (pg.size < 2) continue
                val full: Collection<List<File>> =
                    if (pg[0].length() <= (1L shl 20)) {
                        listOf(pg)
                    } else {
                        pg.groupBy { hashFile(it, 0L) }.filterKeys { it.isNotEmpty() }.values
                    }
                for (g in full) {
                    if (g.size < 2) continue
                    val sorted = g.sortedBy { it.lastModified() }
                    val keep = sorted.first()
                    for (copy in sorted.drop(1)) {
                        out.add(FileItem(copy, copy.length(), "Copia di ${keep.name}"))
                    }
                }
            }
        }
        return out
    }
}
