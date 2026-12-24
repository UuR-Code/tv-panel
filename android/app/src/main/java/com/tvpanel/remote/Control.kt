package com.tvpanel.remote

import android.content.SharedPreferences
import com.tvpanel.adb.AdbClient
import com.tvpanel.data.LinkSender
import com.tvpanel.data.TvStatus

/** Kumanda komutlarını etkin bağlantıya (ADB ya da eşleştirme) yönlendirir. */
class Control(private val adb: AdbClient, prefs: SharedPreferences) {
    val remote = RemoteClient(prefs)

    @Volatile
    var paired = false
        private set

    private val paireds = prefs
    private val adbStatus = TvStatus(adb)

    val ip: String get() = if (paired) remote.ip else adb.ip

    val isConnected: Boolean get() = if (paired) remote.ip.isNotEmpty() else adb.isConnected

    /** Önce ADB'yi dener; olmazsa ve TV eşleştirilmişse kumanda bağlantısına geçer. TV adını döner. */
    fun connect(ip: String): String {
        paired = false
        remote.forget()
        return try {
            adb.connect(ip)
        } catch (e: Exception) {
            if (Paired.get(paireds, ip) == null) throw e
            // Paket ve araç işlemleri eski TV'ye gitmesin.
            adb.forget()
            paired = true
            remote.connect(ip)
        }
    }

    fun key(code: Int) {
        if (paired) remote.key(code) else adb.shell("input keyevent $code")
    }

    fun text(value: String) {
        if (paired) return remote.text(value)
        require(value.all { it.code in 32..126 && it != '\'' }) {
            "ADB ile yalnızca Türkçe harf ve tek tırnak içermeyen metin gönderilebilir."
        }
        adb.shell("input text '${value.replace(" ", "%s")}'")
    }

    fun openLink(sharedText: String) {
        if (paired) remote.openLink(LinkSender.url(sharedText)) else LinkSender(adb).open(sharedText)
    }

    fun status(): String = if (paired) remote.status() else adbStatus.describe()
}
