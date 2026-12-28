package com.tvpanel.data

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Update(val version: String, val page: String)

/** GitHub'daki son sürüme bakar. Ağ çağrısıdır, arka planda çalıştırılmalı. */
object UpdateCheck {
    private const val REPO = "UuR-Code/tv-panel"
    private const val TIMEOUT_MS = 5000

    /** Daha yeni sürüm yoksa ya da ulaşılamazsa null. */
    fun newerThan(current: String): Update? = try {
        val connection = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.setRequestProperty("User-Agent", "TvPanel")
        val release = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        val version = release.getString("tag_name").removePrefix("v")
        val page = release.getString("html_url")
        // Yalnızca bu deponun sayfası açılır.
        if (isNewer(version, current) && page.startsWith("https://github.com/$REPO/")) Update(version, page) else null
    } catch (e: Exception) {
        null // Güncelleme denetimi uygulamanın çalışmasını etkilemez.
    }

    private fun isNewer(candidate: String, current: String): Boolean {
        val a = numbers(candidate)
        val b = numbers(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val difference = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
            if (difference != 0) return difference > 0
        }
        return false
    }

    private fun numbers(version: String) = version.split(".").map { it.toIntOrNull() ?: 0 }
}
