package it.androidcleaner.app

import android.content.ActivityNotFoundException
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.text.format.Formatter
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var storageText: TextView
    private lateinit var storageBar: LinearProgressIndicator
    private lateinit var permText: TextView
    private lateinit var btnPermission: Button
    private lateinit var btnScan: Button
    private lateinit var btnApps: Button
    private lateinit var btnCache: Button
    private lateinit var btnWhatsApp: Button
    private lateinit var statusText: TextView
    private lateinit var scanProgress: LinearProgressIndicator
    private lateinit var list: RecyclerView
    private lateinit var selText: TextView
    private lateinit var btnDelete: Button
    private lateinit var adapter: ResultAdapter

    private val root: File = Environment.getExternalStorageDirectory()

    @Volatile
    private var cancelled = false
    private var scanning = false
    private var deleting = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        toolbar.inflateMenu(R.menu.main_menu)
        toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_theme -> {
                    showThemeDialog()
                    true
                }
                else -> false
            }
        }

        storageText = findViewById(R.id.storageText)
        storageBar = findViewById(R.id.storageBar)
        permText = findViewById(R.id.permText)
        btnPermission = findViewById(R.id.btnPermission)
        btnScan = findViewById(R.id.btnScan)
        btnApps = findViewById(R.id.btnApps)
        btnCache = findViewById(R.id.btnCache)
        btnWhatsApp = findViewById(R.id.btnWhatsApp)
        statusText = findViewById(R.id.statusText)
        scanProgress = findViewById(R.id.scanProgress)
        list = findViewById(R.id.list)
        selText = findViewById(R.id.selText)
        btnDelete = findViewById(R.id.btnDelete)

        adapter = ResultAdapter(root.absolutePath) { updateSelection() }
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter

        btnPermission.setOnClickListener { requestAllFilesAccess() }
        btnScan.setOnClickListener {
            if (scanning) cancelled = true else startScan()
        }
        btnApps.setOnClickListener { startActivity(Intent(this, AppsActivity::class.java)) }
        btnCache.setOnClickListener { openStorageSettings() }
        btnWhatsApp.setOnClickListener { startActivity(Intent(this, WhatsAppActivity::class.java)) }
        btnDelete.setOnClickListener { confirmDelete() }

        updateSelection()
    }

    override fun onResume() {
        super.onResume()
        updateStorageInfo()
        updatePermissionUi()
    }

    // ---- stato memoria e permessi
    private fun updateStorageInfo() {
        try {
            val st = StatFs(root.path)
            val total = st.totalBytes
            val free = st.availableBytes
            val used = total - free
            storageText.text = "Memoria interna: ${Formatter.formatFileSize(this, used)} usati su " +
                "${Formatter.formatFileSize(this, total)}\nLiberi: ${Formatter.formatFileSize(this, free)}"
            storageBar.setProgressCompat(if (total > 0) (used * 100 / total).toInt() else 0, true)
        } catch (e: Exception) {
            storageText.text = "Memoria interna non disponibile"
        }
    }

    private fun updatePermissionUi() {
        val ok = Environment.isExternalStorageManager()
        val vis = if (ok) View.GONE else View.VISIBLE
        permText.visibility = vis
        btnPermission.visibility = vis
    }

    private fun requestAllFilesAccess() {
        try {
            startActivity(
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
            )
        } catch (e: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            } catch (e2: ActivityNotFoundException) {
                Toast.makeText(this, "Apri Impostazioni > App > Accesso speciale > Accesso a tutti i file", Toast.LENGTH_LONG).show()
            }
        }
    }

    // ---- scansione
    private fun startScan() {
        if (!Environment.isExternalStorageManager()) {
            updatePermissionUi()
            Toast.makeText(this, "Concedi prima il permesso di accesso ai file.", Toast.LENGTH_LONG).show()
            return
        }
        scanning = true
        cancelled = false
        btnScan.text = "Annulla"
        scanProgress.visibility = View.VISIBLE
        statusText.text = "Scansione in corso…"
        adapter.setData(emptyList())
        updateSelection()

        Thread {
            val scanner = StorageScanner(
                root,
                onProgress = { msg -> runOnUiThread { if (!isDestroyed) statusText.text = msg } },
                isCancelled = { cancelled }
            )
            val result = try {
                scanner.scan()
            } catch (e: Exception) {
                emptyList()
            }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                scanning = false
                btnScan.text = "Scansiona"
                scanProgress.visibility = View.GONE
                statusText.text = when {
                    cancelled -> "Scansione annullata."
                    result.isEmpty() -> "Non ho trovato nulla da pulire: è tutto in ordine."
                    else -> "Scansione completata. Tocca una categoria per vedere i file."
                }
                adapter.setData(result)
                updateSelection()
            }
        }.start()
    }

    private fun updateSelection() {
        val sel = adapter.selected()
        val total = sel.sumOf { it.size }
        selText.text = if (sel.isEmpty()) {
            "Nessun elemento selezionato"
        } else {
            "${sel.size} selezionati · ${Formatter.formatFileSize(this, total)}"
        }
        btnDelete.isEnabled = sel.isNotEmpty() && !scanning && !deleting
    }

    // ---- eliminazione
    private fun confirmDelete() {
        val sel = adapter.selected()
        if (sel.isEmpty()) return
        val total = sel.sumOf { it.size }
        MaterialAlertDialogBuilder(this)
            .setTitle("Eliminare ${sel.size} elementi?")
            .setMessage(
                "Verranno eliminati definitivamente e libererai circa " +
                    "${Formatter.formatFileSize(this, total)}. L'operazione non si può annullare."
            )
            .setPositiveButton("Elimina") { _, _ -> doDelete(sel) }
            .setNegativeButton("Annulla", null)
            .show()
    }

    private fun doDelete(sel: List<FileItem>) {
        deleting = true
        statusText.text = "Eliminazione in corso…"
        scanProgress.visibility = View.VISIBLE
        updateSelection()
        Thread {
            val res = Cleaner.delete(root, sel)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                deleting = false
                scanProgress.visibility = View.GONE
                if (res.paths.isNotEmpty()) {
                    MediaScannerConnection.scanFile(this, res.paths.toTypedArray(), null, null)
                }
                adapter.removeDeleted()
                updateSelection()
                updateStorageInfo()
                statusText.text = "Eliminati ${res.deleted} elementi, liberati ${Formatter.formatFileSize(this, res.freed)}."
                if (res.failed > 0) {
                    MaterialAlertDialogBuilder(this)
                        .setTitle("Alcuni elementi non sono stati eliminati")
                        .setMessage("${res.failed} elementi non si sono potuti eliminare (in uso o protetti).")
                        .setPositiveButton("OK", null)
                        .show()
                }
            }
        }.start()
    }

    // ---- altre azioni
    private fun openStorageSettings() {
        Toast.makeText(
            this,
            "Apri un'app dall'elenco e tocca «Svuota cache».",
            Toast.LENGTH_LONG
        ).show()
        val intents = listOf(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS), Intent(Settings.ACTION_SETTINGS))
        for (i in intents) {
            try {
                startActivity(i)
                return
            } catch (e: ActivityNotFoundException) {
                // prova la schermata successiva
            }
        }
    }

    private fun showThemeDialog() {
        val options = arrayOf("Come il sistema", "Chiaro", "Scuro")
        val modes = intArrayOf(
            AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,
            AppCompatDelegate.MODE_NIGHT_NO,
            AppCompatDelegate.MODE_NIGHT_YES
        )
        val current = modes.indexOf(ThemePrefs.load(this)).coerceAtLeast(0)
        MaterialAlertDialogBuilder(this)
            .setTitle("Tema")
            .setSingleChoiceItems(options, current) { dialog, which ->
                ThemePrefs.save(this, modes[which])
                AppCompatDelegate.setDefaultNightMode(modes[which])
                dialog.dismiss()
            }
            .setNegativeButton("Chiudi", null)
            .show()
    }
}
