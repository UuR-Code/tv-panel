package com.tvpanel.data

import java.io.File

data class Entry(val batch: Long, val ip: String, val disabled: Boolean, val pkg: String)

/** Yapılan kapatma/açma işlemlerinin kaydı; geri alma buradan okur. */
class Journal(dir: File) {
    private val file = File(dir, "journal.csv")

    fun add(entry: Entry) = file.appendText(line(entry) + "\n")

    /** Bu TV'deki en son işlem grubu. */
    fun lastBatch(ip: String): List<Entry> {
        val mine = read().filter { it.ip == ip }
        val last = mine.lastOrNull()?.batch ?: return emptyList()
        return mine.filter { it.batch == last }
    }

    fun remove(entry: Entry) {
        file.writeText(read().filter { it != entry }.joinToString("") { line(it) + "\n" })
    }

    private fun line(e: Entry) = "${e.batch},${e.ip},${e.disabled},${e.pkg}"

    private fun read(): List<Entry> {
        if (!file.exists()) return emptyList()
        return file.readLines().mapNotNull { text ->
            val parts = text.split(",")
            val batch = parts.getOrNull(0)?.toLongOrNull()
            if (parts.size != 4 || batch == null) null else Entry(batch, parts[1], parts[2].toBoolean(), parts[3])
        }
    }
}
