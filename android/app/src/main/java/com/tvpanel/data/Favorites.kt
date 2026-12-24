package com.tvpanel.data

import android.content.Context

/** Kumandanın üstünde duran favori uygulamalar. */
class Favorites(context: Context) {
    private val prefs = context.getSharedPreferences("tvpanel", Context.MODE_PRIVATE)

    fun list(): List<TvApp> = entries()
        .map { TvApp(it.substringBefore('|'), it.substringAfter('|')) }
        .sortedBy { it.label.lowercase() }

    fun contains(pkg: String) = entries().any { it.substringBefore('|') == pkg }

    /** Ekler veya çıkarır; eklendiyse true döner. */
    fun toggle(app: TvApp): Boolean {
        val others = entries().filter { it.substringBefore('|') != app.pkg }.toSet()
        val added = others.size == entries().size
        prefs.edit().putStringSet(KEY, if (added) others + "${app.pkg}|${app.label}" else others).apply()
        return added
    }

    private fun entries(): Set<String> = prefs.getStringSet(KEY, emptySet()).orEmpty()

    private companion object {
        const val KEY = "favorites"
    }
}
