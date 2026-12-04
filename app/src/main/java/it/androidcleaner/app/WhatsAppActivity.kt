package it.androidcleaner.app

import android.media.MediaScannerConnection
import android.os.Bundle
import android.os.Environment
import android.text.format.Formatter
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import java.io.File

class WhatsAppActivity : AppCompatActivity() {

    private lateinit var ageSpinner: Spinner
    private lateinit var statusText: TextView
    private lateinit var progress: LinearProgressIndicator
    private lateinit var list: RecyclerView
    private lateinit var selText: TextView
    private lateinit var btnScan: Button
    private lateinit var btnDelete: Button
    private lateinit var adapter: ResultAdapter

    private val root: File = Environment.getExternalStorageDirectory()
    private val ages = intArrayOf(0, 30, 90, 180, 365)

    @Volatile
    private var cancelled = false
    private var scanning = false
    private var deleting = false
    private var autoScanned = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_whatsapp)

        findViewById<MaterialToolbar>(R.id.toolbar).setNavigationOnClickListener { finish() }
        ageSpinner = findViewById(R.id.ageSpinner)
        statusText = findViewById(R.id.statusText)
        progress = findViewById(R.id.progress)
        list = findViewById(R.id.list)
        selText = findViewById(R.id.selText)
        btnScan = findViewById(R.id.btnScan)
        btnDelete = findViewById(R.id.btnDelete)

        adapter = ResultAdapter(root.absolutePath) { updateSelection() }
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter

        ageSpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            arrayOf("Tutti i file", "Più vecchi di 30 giorni", "Più vecchi di 3 mesi", "Più vecchi di 6 mesi", "Più vecchi di 1 anno")
        )
        ageSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (autoScanned && !scanning && !deleting) startScan()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        btnScan.setOnClickListener { if (scanning) cancelled = true else startScan() }
        btnDelete.setOnClickListener { confirmDelete() }
        updateSelection()
    }

    override fun onResume() {
        super.onResume()
        if (!Environment.isExternalStorageManager()) {
            statusText.text = "Serve il permesso «Accesso a tutti i file»: concedilo dalla schermata principale di Android Cleaner."
            return
        }
        if (!autoScanned) {
            autoScanned = true
            startScan()
        }
    }

    private fun startScan() {
        if (!Environment.isExternalStorageManager()) {
            statusText.text = "Serve il permesso «Accesso a tutti i file»: concedilo dalla schermata principale."
            return
        }
        scanning = true
        cancelled = false
        btnScan.text = "Annulla"
        progress.visibility = View.VISIBLE
        statusText.text = "Cerco i media di WhatsApp…"
        adapter.setData(emptyList())
        updateSelection()
        val minAge = ages[ageSpinner.selectedItemPosition.coerceIn(0, ages.size - 1)]

        Thread {
            val scanner = WhatsAppScanner(
                root, minAge,
                onProgress = { msg -> runOnUiThread { if (!isDestroyed) statusText.text = msg } },
                isCancelled = { cancelled }
            )
            val res = try {
                scanner.scan()
            } catch (e: Exception) {
                WhatsAppScanner.Result(emptyList(), emptyList())
            }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                scanning = false
                btnScan.text = "Scansiona di nuovo"
                progress.visibility = View.GONE
                statusText.text = when {
                    cancelled -> "Scansione annullata."
                    res.foundFolders.isEmpty() ->
                        "Non ho trovato i media di WhatsApp su questo telefono (WhatsApp non installato, oppure i dati sono in un profilo separato)."
                    res.categories.isEmpty() -> "Nessun file corrisponde al filtro scelto."
                    else -> "Tocca una categoria per vedere i file. Spunta quelli da eliminare."
                }
                adapter.setData(res.categories)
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

    private fun confirmDelete() {
        val sel = adapter.selected()
        if (sel.isEmpty()) return
        val total = sel.sumOf { it.size }
        MaterialAlertDialogBuilder(this)
            .setTitle("Eliminare ${sel.size} file di WhatsApp?")
            .setMessage(
                "Libererai circa ${Formatter.formatFileSize(this, total)}. I messaggi non vengono toccati, " +
                    "ma nelle chat i file eliminati non si apriranno più e WhatsApp potrà riscaricarli " +
                    "solo se sono ancora sui suoi server. L'operazione non si può annullare."
            )
            .setPositiveButton("Elimina") { _, _ -> doDelete(sel) }
            .setNegativeButton("Annulla", null)
            .show()
    }

    private fun doDelete(sel: List<FileItem>) {
        deleting = true
        statusText.text = "Eliminazione in corso…"
        progress.visibility = View.VISIBLE
        updateSelection()
        Thread {
            val res = Cleaner.delete(root, sel)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                deleting = false
                progress.visibility = View.GONE
                if (res.paths.isNotEmpty()) {
                    MediaScannerConnection.scanFile(this, res.paths.toTypedArray(), null, null)
                }
                adapter.removeDeleted()
                updateSelection()
                statusText.text = "Eliminati ${res.deleted} file, liberati ${Formatter.formatFileSize(this, res.freed)}."
                if (res.failed > 0) {
                    MaterialAlertDialogBuilder(this)
                        .setTitle("Alcuni file non sono stati eliminati")
                        .setMessage("${res.failed} file non si sono potuti eliminare (in uso o protetti).")
                        .setPositiveButton("OK", null)
                        .show()
                }
            }
        }.start()
    }
}
