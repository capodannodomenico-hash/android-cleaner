package it.androidcleaner.app

import android.text.format.Formatter
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

sealed class Row {
    class Header(val cat: Category) : Row()
    class Entry(val cat: Category, val item: FileItem) : Row()
}

class ResultAdapter(
    private val rootPath: String,
    private val onSelectionChanged: () -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private var categories: List<Category> = emptyList()
    private var rows: List<Row> = emptyList()

    fun setData(c: List<Category>) {
        categories = c
        rebuild()
    }

    fun selected(): List<FileItem> =
        categories.flatMap { c -> c.items.filter { it.checked } }.distinctBy { it.file.path }

    /** Toglie dall'elenco i file che non esistono più. */
    fun removeDeleted() {
        for (c in categories) c.items.removeAll { !it.file.exists() }
        categories = categories.filter { it.items.isNotEmpty() }
        rebuild()
    }

    private fun rebuild() {
        val list = ArrayList<Row>()
        for (c in categories) {
            list.add(Row.Header(c))
            if (c.expanded) for (i in c.items) list.add(Row.Entry(c, i))
        }
        rows = list
        notifyDataSetChanged()
    }

    private fun afterToggle(cat: Category) {
        val idx = rows.indexOfFirst { it is Row.Header && it.cat === cat }
        if (idx >= 0) notifyItemChanged(idx)
        onSelectionChanged()
    }

    override fun getItemViewType(position: Int): Int = if (rows[position] is Row.Header) 0 else 1

    override fun getItemCount(): Int = rows.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == 0) {
            HeaderVH(inflater.inflate(R.layout.item_category, parent, false))
        } else {
            EntryVH(inflater.inflate(R.layout.item_file, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is Row.Header -> (holder as HeaderVH).bind(row.cat)
            is Row.Entry -> (holder as EntryVH).bind(row.cat, row.item)
        }
    }

    inner class HeaderVH(v: View) : RecyclerView.ViewHolder(v) {
        private val check: CheckBox = v.findViewById(R.id.catCheck)
        private val title: TextView = v.findViewById(R.id.catTitle)
        private val sub: TextView = v.findViewById(R.id.catSub)
        private val arrow: TextView = v.findViewById(R.id.catArrow)

        fun bind(cat: Category) {
            val ctx = itemView.context
            title.text = cat.title
            val sel = cat.items.count { it.checked }
            sub.text = "${cat.items.size} elementi · ${Formatter.formatFileSize(ctx, cat.totalSize)}" +
                (if (sel > 0) " · $sel selezionati" else "") + "\n" + cat.description
            arrow.text = if (cat.expanded) "▾" else "▸"
            check.isChecked = cat.items.isNotEmpty() && cat.items.all { it.checked }
            check.setOnClickListener {
                val value = check.isChecked
                cat.items.forEach { it.checked = value }
                notifyDataSetChanged()
                onSelectionChanged()
            }
            itemView.setOnClickListener {
                cat.expanded = !cat.expanded
                rebuild()
            }
        }
    }

    inner class EntryVH(v: View) : RecyclerView.ViewHolder(v) {
        private val check: CheckBox = v.findViewById(R.id.fileCheck)
        private val name: TextView = v.findViewById(R.id.fileName)
        private val path: TextView = v.findViewById(R.id.filePath)
        private val size: TextView = v.findViewById(R.id.fileSize)

        fun bind(cat: Category, item: FileItem) {
            name.text = item.file.name
            val parent = item.file.parent ?: ""
            val rel = if (parent.startsWith(rootPath)) parent.removePrefix(rootPath).ifEmpty { "/" } else parent
            path.text = if (item.note != null) "$rel · ${item.note}" else rel
            size.text = if (item.size > 0) Formatter.formatFileSize(itemView.context, item.size) else ""
            check.isChecked = item.checked
            check.setOnClickListener {
                item.checked = check.isChecked
                afterToggle(cat)
            }
            itemView.setOnClickListener { check.performClick() }
        }
    }
}
