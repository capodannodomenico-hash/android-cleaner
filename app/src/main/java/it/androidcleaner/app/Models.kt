package it.androidcleaner.app

import java.io.File

class FileItem(
    val file: File,
    val size: Long,
    val note: String? = null,
    var checked: Boolean = false
)

class Category(
    val key: String,
    val title: String,
    val description: String,
    val items: MutableList<FileItem>,
    var expanded: Boolean = false
) {
    val totalSize: Long get() = items.sumOf { it.size }
}
