package it.androidcleaner.app

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.os.UserHandle
import android.os.storage.StorageManager
import android.provider.Settings
import android.text.format.DateUtils
import android.text.format.Formatter
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ImageView
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import java.util.Locale

class AppRow(
    val pkg: String,
    val label: String,
    val icon: Drawable?,
    val total: Long,      // -1 se non disponibile
    val cache: Long,
    val lastUsed: Long    // 0 = mai / sconosciuto
)

class AppsActivity : AppCompatActivity() {

    private lateinit var usageBox: View
    private lateinit var spinner: Spinner
    private lateinit var progress: LinearProgressIndicator
    private lateinit var list: RecyclerView
    private val adapter = AppAdapter { row -> showAppDialog(row) }

    private var rows: List<AppRow> = emptyList()
    private var sortIndex = 0
    private var hasUsage = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_apps)

        findViewById<MaterialToolbar>(R.id.toolbar).setNavigationOnClickListener { finish() }
        usageBox = findViewById(R.id.usageBox)
        spinner = findViewById(R.id.sortSpinner)
        progress = findViewById(R.id.appsProgress)
        list = findViewById(R.id.appsList)

        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter

        findViewById<Button>(R.id.btnUsage).setOnClickListener {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }

        spinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            arrayOf("Per dimensione", "Meno usate", "Per nome")
        )
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                sortIndex = position
                showSorted()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    override fun onResume() {
        super.onResume()
        loadApps()
    }

    private fun hasUsageAccess(): Boolean {
        val ops = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = ops.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun loadApps() {
        hasUsage = hasUsageAccess()
        usageBox.visibility = if (hasUsage) View.GONE else View.VISIBLE
        progress.visibility = View.VISIBLE
        val usage = hasUsage

        Thread {
            val pm = packageManager
            val ssm = getSystemService(Context.STORAGE_STATS_SERVICE) as StorageStatsManager
            val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val now = System.currentTimeMillis()

            val lastUsed: Map<String, Long> = if (usage) {
                try {
                    usm.queryAndAggregateUsageStats(now - 365L * 24 * 3600 * 1000, now)
                        .mapValues { it.value.lastTimeUsed }
                } catch (e: Exception) {
                    emptyMap()
                }
            } else {
                emptyMap()
            }

            val out = ArrayList<AppRow>()
            for (ai in pm.getInstalledApplications(0)) {
                if (ai.packageName == packageName) continue
                if ((ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0) continue
                var total = -1L
                var cache = 0L
                if (usage) {
                    try {
                        val st = ssm.queryStatsForPackage(
                            StorageManager.UUID_DEFAULT, ai.packageName, UserHandle.getUserHandleForUid(ai.uid)
                        )
                        total = st.appBytes + st.dataBytes
                        cache = st.cacheBytes
                    } catch (e: Exception) {
                        // dimensione non disponibile per questa app
                    }
                }
                val label = try {
                    pm.getApplicationLabel(ai).toString()
                } catch (e: Exception) {
                    ai.packageName
                }
                val icon = try {
                    pm.getApplicationIcon(ai)
                } catch (e: Exception) {
                    null
                }
                out.add(AppRow(ai.packageName, label, icon, total, cache, lastUsed[ai.packageName] ?: 0L))
            }

            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                rows = out
                progress.visibility = View.GONE
                showSorted()
            }
        }.start()
    }

    private fun showSorted() {
        val sorted = when (sortIndex) {
            0 -> rows.sortedByDescending { it.total }
            1 -> rows.sortedBy { it.lastUsed }
            else -> rows.sortedBy { it.label.lowercase(Locale.getDefault()) }
        }
        adapter.submit(sorted, hasUsage)
    }

    private fun showAppDialog(row: AppRow) {
        MaterialAlertDialogBuilder(this)
            .setTitle(row.label)
            .setItems(arrayOf("Informazioni app (da qui puoi svuotare la cache)", "Disinstalla")) { _, which ->
                try {
                    if (which == 0) {
                        startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${row.pkg}"))
                        )
                    } else {
                        startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${row.pkg}")))
                    }
                } catch (e: Exception) {
                    // nessuna app può gestire la richiesta
                }
            }
            .setNegativeButton("Annulla", null)
            .show()
    }
}

class AppAdapter(private val onClick: (AppRow) -> Unit) : RecyclerView.Adapter<AppAdapter.VH>() {
    private var items: List<AppRow> = emptyList()
    private var usage = false

    fun submit(list: List<AppRow>, hasUsage: Boolean) {
        items = list
        usage = hasUsage
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_app, parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val row = items[position]
        val ctx = holder.itemView.context
        holder.icon.setImageDrawable(row.icon)
        holder.name.text = row.label
        val sizeText = if (row.total >= 0) {
            "Occupa ${Formatter.formatFileSize(ctx, row.total)} (cache ${Formatter.formatFileSize(ctx, row.cache)})"
        } else {
            "Dimensione non disponibile"
        }
        val usedText = when {
            !usage -> ""
            row.lastUsed <= 0L -> "\nMai usata (o non usata da oltre un anno)"
            else -> "\nUltimo uso: " + DateUtils.getRelativeTimeSpanString(
                row.lastUsed, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS
            )
        }
        holder.details.text = sizeText + usedText
        holder.itemView.setOnClickListener { onClick(row) }
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val icon: ImageView = v.findViewById(R.id.appIcon)
        val name: TextView = v.findViewById(R.id.appName)
        val details: TextView = v.findViewById(R.id.appDetails)
    }
}
