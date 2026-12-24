package com.tvpanel.ui

import android.app.AlertDialog
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.tvpanel.MainActivity
import com.tvpanel.data.Gallery
import com.tvpanel.data.Journal
import com.tvpanel.data.Maintenance
import com.tvpanel.data.Packages
import java.io.File

/** TV bilgisi, ana ekran, APK kurma ve yeniden başlatma. */
class ToolsScreen(private val host: MainActivity) : ScrollView(host) {
    private val packages = Packages(host.adb, Journal(host.filesDir))
    private val status = TextView(host).apply { textSize = 16f; setPadding(0, 24, 0, 0) }
    private val buttons = mutableListOf<Button>()
    private val maintenance = Maintenance(host.adb)
    private val preview = ImageView(host).apply { adjustViewBounds = true }

    init {
        addView(LinearLayout(host).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 16, 32, 48)
            addView(button("TV bilgisi") { showInfo() })
            addView(button("TV ekran görüntüsü al") { screenshot() })
            addView(button("TV'de boş alan") { run({ maintenance.freeSpace() }) { status.text = it } })
            addView(button("Önbellekleri temizle") { clearCaches() })
            addView(button("APK seç ve TV'ye kur") { host.pickApk { install(it) } })
            addView(button("LtvLauncher'ı ana ekran yap") { setHome() })
            addView(button("Eski ana ekranı geri getir") { restoreHome() })
            addView(button("TV'yi yeniden başlat") { reboot() })
            addView(status)
            addView(preview)
        })
    }

    private fun showInfo() = run({
        fun prop(name: String) = host.adb.shell("getprop $name")
        val list = packages.list()
        "Model: ${prop("ro.product.model")} (${prop("ro.product.manufacturer")})\n" +
            "Android: ${prop("ro.build.version.release")} (API ${prop("ro.build.version.sdk")})\n" +
            "İşlemci: ${prop("ro.product.cpu.abi")}\n" +
            "Paketler: ${list.size} toplam, ${list.count { it.disabled }} kapalı"
    }) { status.text = it }

    private fun screenshot() = run({
        val shot = File(host.cacheDir, "ekran.png")
        try {
            maintenance.screenshot(shot)
            val bitmap = BitmapFactory.decodeFile(shot.path) ?: throw IllegalStateException("Görüntü okunamadı.")
            bitmap to Gallery.save(host, shot)
        } finally {
            shot.delete()
        }
    }) { (bitmap, place) ->
        preview.setImageBitmap(bitmap)
        status.text = "Kaydedildi: $place"
    }

    private fun clearCaches() {
        if (!host.adb.isConnected) return host.toast("Önce TV'ye bağlanın.")
        confirm("Uygulama önbellekleri silinecek. Hesaplar ve ayarlar kalır.") {
            run({
                val before = maintenance.freeSpace()
                maintenance.clearCaches()
                "Önce: $before\nSonra: ${maintenance.freeSpace()}"
            }) { status.text = it }
        }
    }

    private fun install(uri: Uri) = run({
        val apk = File(host.cacheDir, "kurulacak.apk")
        try {
            val source = host.contentResolver.openInputStream(uri) ?: throw IllegalStateException("Dosya açılamadı.")
            source.use { input -> apk.outputStream().use { input.copyTo(it) } }
            host.adb.install(apk)
        } finally {
            apk.delete()
        }
    }) { status.text = "Kurulum başarılı." }

    private fun setHome() = run({ packages.homeCandidates() }) { found ->
        when {
            found.isEmpty() -> status.text = "Kapatılacak başka ana ekran yok."
            found.size == 1 -> confirmHome(found[0])
            else -> AlertDialog.Builder(context)
                .setTitle("Hangi ana ekran kapatılsın?")
                .setItems(found.toTypedArray()) { _, index -> confirmHome(found[index]) }
                .show()
        }
    }

    private fun confirmHome(name: String) {
        confirm("$name kapatılacak (silinmez) ve Home tuşu LtvLauncher'ı açacak.") {
            run({ packages.disableHome(name) }) { status.text = if (it) "Ana ekran değiştirildi." else "Kapatılamadı." }
        }
    }

    private fun restoreHome() = run({ packages.restoreHome() }) {
        status.text = if (it.isEmpty()) "Kapatılmış eski ana ekran bulunamadı." else "Açıldı: ${it.joinToString()}"
    }

    private fun reboot() {
        if (!host.adb.isConnected) return host.toast("Önce TV'ye bağlanın.")
        confirm("TV yeniden başlatılsın mı?") {
            run({
                host.adb.shell("(sleep 1; reboot) >/dev/null 2>&1 &")
                host.adb.disconnect()
            }) { status.text = "TV yeniden başlıyor, bir dakika sonra tekrar bağlanın." }
        }
    }

    private fun confirm(message: String, action: () -> Unit) {
        AlertDialog.Builder(context)
            .setMessage(message)
            .setPositiveButton("Devam") { _, _ -> action() }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun <T> run(task: () -> T, onDone: (T) -> Unit) {
        setBusy(true)
        status.text = "Çalışıyor..."
        host.runTask(task, { setBusy(false); status.text = ""; onDone(it) }, { setBusy(false); status.text = "Hata: $it" })
    }

    private fun setBusy(busy: Boolean) = buttons.forEach { it.isEnabled = !busy }

    private fun button(label: String, action: () -> Unit) = Button(host).apply {
        text = label
        isAllCaps = false
        setOnClickListener { action() }
        buttons.add(this)
    }
}
