package it.androidcleaner.app

import java.io.File
import java.nio.file.Files
import java.util.Locale

/**
 * Cerca i media di WhatsApp / WhatsApp Business. Non tocca mai i messaggi:
 * legge solo le cartelle Media e l'elenco dei backup locali. Non elimina nulla.
 */
class WhatsAppScanner(
    private val root: File,
    private val minAgeDays: Int,
    private val onProgress: (String) -> Unit,
    private val isCancelled: () -> Boolean
) {
    class Result(val categories: List<Category>, val foundFolders: List<String>)

    private class Type(val keyword: String, val key: String, val title: String)

    private val sep = File.separator
    // l'ordine conta: i nomi più specifici prima ("video notes" contiene "video")
    private val types = listOf(
        Type("video notes", "videonotes", "Messaggi video"),
        Type("voice", "voice", "Note vocali"),
        Type("images", "images", "Immagini"),
        Type("video", "video", "Video"),
        Type("audio", "audio", "Audio"),
        Type("documents", "docs", "Documenti"),
        Type("gif", "gif", "GIF animate"),
        Type("sticker", "stickers", "Sticker"),
        Type("profile", "profile", "Foto profilo")
    )

    private val cutoff: Long =
        if (minAgeDays > 0) System.currentTimeMillis() - minAgeDays * 86_400_000L else Long.MAX_VALUE
    private val buckets = LinkedHashMap<String, MutableList<FileItem>>()
    private val titles = HashMap<String, String>()
    private var count = 0

    fun scan(): Result {
        val bases = ArrayList<File>()
        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            val mediaRoot = File(root, "Android" + sep + "media" + sep + pkg)
            mediaRoot.listFiles()?.forEach {
                if (it.isDirectory && it.name.startsWith("WhatsApp")) bases.add(it)
            }
        }
        for (n in listOf("WhatsApp", "WhatsApp Business")) {
            val d = File(root, n)
            if (d.isDirectory) bases.add(d)
        }

        val found = ArrayList<String>()
        for (base in bases) {
            if (isCancelled()) break
            found.add(base.absolutePath.removePrefix(root.absolutePath))
            scanBase(base)
        }

        val cats = buckets.entries.map { entry ->
            val key = entry.key
            val items = entry.value.sortedByDescending { it.size }.toMutableList()
            items.forEach { it.checked = (key == "statuses") }
            Category(key, titles[key] ?: key, describe(key), items)
        }.sortedByDescending { it.totalSize }
        return Result(cats, found)
    }

    private fun describe(key: String): String = when {
        key == "statuses" -> "Stati già visualizzati, conservati temporaneamente da WhatsApp."
        key == "backups" -> "Backup locali delle chat: il più recente viene conservato."
        key.endsWith("_sent") -> "Copie di ciò che hai inviato: restano anche a chi le ha ricevute."
        key == "profile" -> "Foto profilo dei contatti salvate sul telefono."
        else -> "Eliminandoli, nella chat resterà il segnaposto e il file non si aprirà più."
    }

    private fun add(key: String, title: String, item: FileItem) {
        titles[key] = title
        buckets.getOrPut(key) { mutableListOf() }.add(item)
    }

    private fun scanBase(base: File) {
        val media = File(base, "Media")
        media.listFiles()?.forEach { d ->
            if (isCancelled()) return
            if (!d.isDirectory) return@forEach
            val name = d.name.lowercase(Locale.ROOT)
            if (name == ".statuses") {
                walk(d, d, "statuses", "Stati visualizzati", false, 0)
                return@forEach
            }
            val t = types.firstOrNull { name.contains(it.keyword) } ?: return@forEach
            walk(d, d, t.key, t.title, t.key != "profile", 0)
        }
        collectBackups(base)
    }

    private fun isSent(f: File, typeDir: File): Boolean {
        val rel = f.absolutePath.removePrefix(typeDir.absolutePath + sep)
        return rel.startsWith("Sent$sep", ignoreCase = true)
    }

    private fun walk(dir: File, typeDir: File, key: String, title: String, directional: Boolean, depth: Int) {
        if (isCancelled() || depth > 20) return
        val children = dir.listFiles() ?: return
        for (c in children) {
            if (isCancelled()) return
            if (Files.isSymbolicLink(c.toPath())) continue
            if (c.isDirectory) {
                // "Private" contiene i media delle chat archiviate o bloccate: non si tocca
                if (depth == 0 && c.name.equals("Private", ignoreCase = true)) continue
                walk(c, typeDir, key, title, directional, depth + 1)
            } else {
                if (c.name.equals(".nomedia", ignoreCase = true)) continue
                count++
                if (count % 200 == 0) onProgress("Analizzo i media di WhatsApp… ($count)")
                if (c.lastModified() > cutoff) continue
                val item = FileItem(c, c.length())
                if (!directional) {
                    add(key, title, item)
                } else if (isSent(c, typeDir)) {
                    add(key + "_sent", "Inviati – $title", item)
                } else {
                    add(key, "Ricevuti – $title", item)
                }
            }
        }
    }

    private fun collectBackups(base: File) {
        val dbDir = File(base, "Databases")
        val files = dbDir.listFiles { f ->
            val n = f.name.lowercase(Locale.ROOT)
            f.isFile && n.startsWith("msgstore") && n.contains(".crypt")
        } ?: return
        if (files.size < 2) return
        val sorted = files.sortedByDescending { it.lastModified() }
        for (f in sorted.drop(1)) {
            add("backups", "Vecchi backup locali delle chat", FileItem(f, f.length(), "Il più recente resta"))
        }
    }
}
