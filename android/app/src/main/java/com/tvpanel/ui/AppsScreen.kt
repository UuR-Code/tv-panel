package com.tvpanel.ui

import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.tvpanel.MainActivity
import com.tvpanel.data.Apps
import com.tvpanel.data.Favorites
import com.tvpanel.data.TvApp

/** TV'deki uygulamaları listeler, dokununca açar. */
class AppsScreen(private val host: MainActivity) : ScrollView(host) {
    private val apps = Apps(host.adb)
    private val favorites = Favorites(host)
    private val status = TextView(host)
    private val list = LinearLayout(host).apply { orientation = LinearLayout.VERTICAL }
    private var loadedIp = ""

    init {
        addView(LinearLayout(host).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 8, 24, 48)
            addView(Button(host).apply { text = "Yenile"; isAllCaps = false; setOnClickListener { load() } })
            addView(TextView(host).apply { text = "Basılı tut: favorilere ekle / çıkar" })
            addView(status)
            addView(list)
        })
    }

    /** Sekme açılınca: bu TV'nin listesi henüz yoksa yükle. */
    fun open() {
        if (host.adb.isConnected && loadedIp != host.adb.ip) load()
    }

    private fun title(app: TvApp) =
        (if (favorites.contains(app.pkg)) "★ " else "") + "${app.label}\n${app.pkg}"

    private fun load() {
        status.text = "Yükleniyor..."
        list.removeAllViews()
        host.runTask({ host.adb.ip to apps.list() }, { (ip, found) ->
            loadedIp = ip
            status.text = "${found.size} uygulama"
            list.removeAllViews()
            found.forEach { app ->
                list.addView(Button(context).apply {
                    text = title(app)
                    isAllCaps = false
                    setOnClickListener { host.runTask({ apps.launch(app.pkg) }, {}, { host.toast(it) }) }
                    setOnLongClickListener {
                        val added = favorites.toggle(app)
                        text = title(app)
                        host.toast(if (added) "Favorilere eklendi." else "Favorilerden çıkarıldı.")
                        true
                    }
                })
            }
        }, { status.text = "Hata: $it" })
    }
}
