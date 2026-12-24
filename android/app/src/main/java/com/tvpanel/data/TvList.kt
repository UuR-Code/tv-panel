package com.tvpanel.data

import android.content.SharedPreferences

data class SavedTv(val ip: String, val name: String)

/** Daha önce bağlanılan TV'ler. */
class TvList(private val prefs: SharedPreferences) {
    fun list(): List<SavedTv> = entries()
        .map { SavedTv(it.substringBefore('|'), it.substringAfter('|')) }
        .sortedBy { it.name.lowercase() }

    /** İlk bağlantıda ekler; kullanıcının verdiği adı ezmez. */
    fun addIfMissing(ip: String, name: String) {
        if (list().none { it.ip == ip }) save(ip, name)
    }

    fun save(ip: String, name: String) = write(without(ip) + "$ip|$name")

    fun remove(ip: String) = write(without(ip))

    private fun without(ip: String) = entries().filter { it.substringBefore('|') != ip }.toSet()

    private fun entries(): Set<String> = prefs.getStringSet(KEY, emptySet()).orEmpty()

    private fun write(values: Set<String>) = prefs.edit().putStringSet(KEY, values).apply()

    private companion object {
        const val KEY = "tvs"
    }
}
