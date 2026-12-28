package com.tvpanel.data

import com.tvpanel.str
import com.tvpanel.R
import com.tvpanel.adb.AdbClient

/** Paylaşılan metindeki bağlantıyı TV'de açar. Arka plan iş parçacığından çağrılmalı. */
class LinkSender(private val adb: AdbClient) {
    fun open(sharedText: String) {
        val url = url(sharedText)
        val target = if (YOUTUBE.containsMatchIn(url)) " com.google.android.youtube.tv" else ""
        val output = adb.shell("am start -a android.intent.action.VIEW -d '$url'$target")
        check(!output.contains("Error")) { str(R.string.link_no_app) }
    }

    companion object {
        /** Metindeki bağlantı; YouTube adresleri tek biçime çevrilir. */
        fun url(sharedText: String): String {
            val found = LINK.find(sharedText)?.value ?: throw IllegalArgumentException(str(R.string.link_missing))
            val video = YOUTUBE.find(found)?.groupValues?.get(1)
            return if (video == null) found else "https://www.youtube.com/watch?v=$video"
        }

        // Tırnak ve boşluk içermez; komutta tek tırnak içine güvenle konur.
        private val LINK = Regex("https?://[A-Za-z0-9._~:/?#@!&()*+,;=%\\-]+")
        private val YOUTUBE = Regex("(?:youtu\\.be/|youtube\\.com/(?:watch\\?(?:[^#]*&)?v=|shorts/|live/))([A-Za-z0-9_-]{11})")
    }
}
