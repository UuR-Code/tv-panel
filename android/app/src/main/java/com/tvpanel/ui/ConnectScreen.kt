package com.tvpanel.ui

import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.tvpanel.MainActivity
import com.tvpanel.data.AdbGuide
import com.tvpanel.data.SavedTv
import com.tvpanel.data.TvList
import com.tvpanel.remote.Pairing
import com.tvpanel.scan.TvScanner

/** TV arama ve bağlanma ekranı. */
class ConnectScreen(private val host: MainActivity) : LinearLayout(host) {
    private val prefs = host.getSharedPreferences("tvpanel", Context.MODE_PRIVATE)
    private val status = TextView(host).apply { textSize = 16f; text = "Bağlı değil." }
    private val results = LinearLayout(host).apply { orientation = VERTICAL }
    private val tvs = TvList(prefs)
    private val names = mutableMapOf<String, String>()
    private val saved = LinearLayout(host).apply { orientation = VERTICAL }
    private val ipField = EditText(host).apply {
        hint = "TV IP adresi, örn. 192.168.1.50"
        inputType = InputType.TYPE_CLASS_PHONE
        setText(prefs.getString(KEY_IP, ""))
    }

    init {
        orientation = VERTICAL
        setPadding(32, 32, 32, 32)
        addView(status)
        addView(saved)
        addView(Button(host).apply { text = "TV ara"; setOnClickListener { search(this) } })
        addView(results)
        addView(ipField)
        addView(Button(host).apply { text = "Bağlan"; setOnClickListener { connect(ipField.text.toString().trim()) } })
        addView(Button(host).apply { text = "Kodla eşleştir (ADB gerekmez)"; setOnClickListener { pair(ipField.text.toString().trim()) } })
        addView(Button(host).apply { text = "ADB nasıl açılır?"; setOnClickListener { showGuide(ipField.text.toString().trim()) } })
        showSaved()
        // Son kullanılan TV'ye açılışta kendiliğinden bağlan.
        prefs.getString(KEY_IP, null)?.let { saved -> post { connect(saved, byUser = false) } }
    }

    private fun search(button: Button) {
        status.text = "Ağ taranıyor..."
        results.removeAllViews()
        // Tarama sürerken ikinci bir tarama başlayıp aynı TV'leri tekrar eklemesin.
        button.isEnabled = false
        host.runTask({ TvScanner.scan() }, { found ->
            button.isEnabled = true
            results.removeAllViews()
            found.forEach { names[it.ip] = it.name }
            // Kayıtlı TV'ler zaten üstte listeleniyor.
            val known = tvs.list().map { it.ip }.toSet()
            val fresh = found.distinctBy { it.ip }.filterNot { it.ip in known }
            status.text = when {
                found.isEmpty() -> "TV bulunamadı."
                fresh.isEmpty() -> "Yeni cihaz yok; bulunanlar kayıtlı listede."
                else -> "${fresh.size} yeni cihaz bulundu."
            }
            fresh.forEach { tv ->
                results.addView(Button(context).apply {
                    text = "${tv.name}  -  ${tv.ip}"
                    setOnClickListener { ipField.setText(tv.ip); connect(tv.ip) }
                })
            }
        }, {
            button.isEnabled = true
            status.text = "Tarama hatası: $it"
        })
    }

    private fun connect(ip: String, byUser: Boolean = true) {
        if (ip.isEmpty()) {
            status.text = "IP adresi girin."
            return
        }
        status.text = "Bağlanıyor... TV'de izin penceresi çıkarsa onaylayın."
        host.runTask({ host.control.connect(ip) }, { model ->
            prefs.edit().putString(KEY_IP, ip).apply()
            tvs.addIfMissing(ip, model)
            ipField.setText(ip)
            showSaved()
            val mode = if (host.control.paired) "\nKodla eşleştirme: yalnızca kumanda, yazı ve link." else ""
            status.text = "Bağlı: $model ($ip)$mode"
            host.showRemote()
        }, {
            status.text = "Bağlanılamadı: $it\nTV açık mı, USB/ADB hata ayıklama açık mı?"
            if (byUser) offerOptions(ip)
        })
    }

    private fun offerOptions(ip: String) {
        AlertDialog.Builder(context)
            .setTitle("ADB ile bağlanılamadı")
            .setMessage("ADB'yi açabilir ya da ADB olmadan kodla eşleştirebilirsin (yalnızca kumanda, yazı ve link).")
            .setPositiveButton("Kodla eşleştir") { _, _ -> pair(ip) }
            .setNeutralButton("ADB nasıl açılır?") { _, _ -> showGuide(ip) }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun showGuide(ip: String) {
        val name = names[ip] ?: tvs.list().firstOrNull { it.ip == ip }?.name.orEmpty()
        AlertDialog.Builder(context)
            .setTitle("ADB nasıl açılır?")
            .setMessage(AdbGuide.steps(name))
            .setPositiveButton("Tamam", null)
            .show()
    }

    private fun pair(ip: String) {
        if (ip.isEmpty()) {
            status.text = "IP adresi girin."
            return
        }
        status.text = "Eşleştirme başlatılıyor..."
        val pairing = Pairing(ip, prefs)
        host.runTask({
            try {
                pairing.start()
            } catch (e: Exception) {
                pairing.close()
                throw e
            }
        }, { askCode(ip, pairing) }, { status.text = "Eşleştirme başlatılamadı: $it" })
    }

    private fun askCode(ip: String, pairing: Pairing) {
        status.text = "TV ekranındaki kodu girin."
        val field = EditText(context).apply { hint = "6 karakterli kod"; isSingleLine = true }
        AlertDialog.Builder(context)
            .setTitle("TV'deki kod")
            .setView(field)
            .setCancelable(false)
            .setPositiveButton("Eşleştir") { _, _ ->
                val code = field.text.toString().trim()
                host.runTask({ pairing.finish(code) }, { connect(ip) }, { status.text = "Eşleştirilemedi: $it" })
            }
            .setNegativeButton("Vazgeç") { _, _ -> host.runTask({ pairing.close() }, {}, {}) }
            .show()
    }

    private fun showSaved() {
        saved.removeAllViews()
        val known = tvs.list()
        if (known.isEmpty()) return
        saved.addView(TextView(context).apply { text = "Kayıtlı TV'lerim (basılı tut: adlandır / sil)" })
        val current = if (host.control.isConnected) host.control.ip else ""
        known.forEach { tv ->
            saved.addView(Button(context).apply {
                text = (if (tv.ip == current) "✓ " else "") + "${tv.name}  -  ${tv.ip}"
                isAllCaps = false
                setOnClickListener { connect(tv.ip) }
                setOnLongClickListener { edit(tv); true }
            })
        }
    }

    private fun edit(tv: SavedTv) {
        val field = EditText(context).apply { setText(tv.name); isSingleLine = true }
        AlertDialog.Builder(context)
            .setTitle(tv.ip)
            .setView(field)
            .setPositiveButton("Kaydet") { _, _ ->
                val name = field.text.toString().trim()
                if (name.isNotEmpty()) tvs.save(tv.ip, name)
                showSaved()
            }
            .setNeutralButton("Sil") { _, _ -> tvs.remove(tv.ip); showSaved() }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private companion object {
        const val KEY_IP = "lastIp"
    }
}
