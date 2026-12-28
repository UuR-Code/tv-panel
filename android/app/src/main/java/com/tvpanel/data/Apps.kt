package com.tvpanel.data

import com.tvpanel.str
import com.tvpanel.R
import com.tvpanel.adb.AdbClient

data class TvApp(val pkg: String, val label: String)

/** TV'deki açılabilir uygulamalar. Arka plan iş parçacığından çağrılmalı. */
class Apps(private val adb: AdbClient) {
    fun list(): List<TvApp> = CATEGORIES
        .flatMap { category ->
            val output = adb.shell("cmd package query-activities -a android.intent.action.MAIN -c $category")
            Regex("packageName=(\\S+)").findAll(output).map { it.groupValues[1] }.toList()
        }
        .distinct()
        .filter { SAFE_NAME.matches(it) }
        .map { TvApp(it, label(it)) }
        .sortedBy { it.label.lowercase() }

    fun launch(pkg: String) {
        require(SAFE_NAME.matches(pkg)) { str(R.string.invalid_package) }
        val output = adb.shell("monkey -p $pkg ${CATEGORIES.joinToString(" ") { "-c $it" }} 1")
        check(!output.contains("No activities found")) { str(R.string.app_open_failed) }
    }

    private fun label(pkg: String) = KNOWN[pkg]
        ?: str(R.string.app_settings).takeIf { pkg == "com.android.tv.settings" }
        ?: pkg.split(".").filterNot { it in GENERIC }.lastOrNull()?.replaceFirstChar { it.uppercase() }
        ?: pkg

    private companion object {
        val SAFE_NAME = Regex("[A-Za-z0-9_.]+")
        val CATEGORIES = listOf("android.intent.category.LEANBACK_LAUNCHER", "android.intent.category.LAUNCHER")
        val GENERIC = setOf("com", "org", "net", "tv", "android", "app", "apps", "androidtv", "leanback", "launcher")
        val KNOWN = mapOf(
            "com.google.android.youtube.tv" to "YouTube",
            "com.netflix.ninja" to "Netflix",
            "com.android.vending" to "Play Store",
            "com.sony.dtv.tvx" to "TV",
            "com.spotify.tv.android" to "Spotify",
            "com.amazon.amazonvideo.livingroom" to "Prime Video",
            "com.disney.disneyplus" to "Disney+",
            "com.plexapp.android" to "Plex",
            "org.xbmc.kodi" to "Kodi",
            "org.videolan.vlc" to "VLC",
            "com.leanbitlab.ltvL" to "LtvLauncher",
        )
    }
}
