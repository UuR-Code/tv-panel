package com.tvpanel.ui

import com.tvpanel.str
import com.tvpanel.R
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
    private val status = TextView(host).apply { textSize = 16f; text = str(R.string.not_connected) }
    private val results = LinearLayout(host).apply { orientation = VERTICAL }
    private val tvs = TvList(prefs)
    private val names = mutableMapOf<String, String>()
    private val saved = LinearLayout(host).apply { orientation = VERTICAL }
    private val ipField = EditText(host).apply {
        hint = str(R.string.ip_hint)
        inputType = InputType.TYPE_CLASS_PHONE
        setText(prefs.getString(KEY_IP, ""))
    }

    init {
        orientation = VERTICAL
        setPadding(32, 32, 32, 32)
        addView(status)
        addView(saved)
        addView(Button(host).apply { text = str(R.string.search_tv); setOnClickListener { search(this) } })
        addView(results)
        addView(ipField)
        addView(Button(host).apply { text = str(R.string.connect); setOnClickListener { connect(ipField.text.toString().trim()) } })
        addView(Button(host).apply { text = str(R.string.pair_with_code); setOnClickListener { pair(ipField.text.toString().trim()) } })
        addView(Button(host).apply { text = str(R.string.how_to_adb); setOnClickListener { showGuide(ipField.text.toString().trim()) } })
        showSaved()
        // Son kullanılan TV'ye açılışta kendiliğinden bağlan.
        prefs.getString(KEY_IP, null)?.let { saved -> post { connect(saved, byUser = false) } }
    }

    private fun search(button: Button) {
        status.text = str(R.string.scanning)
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
                found.isEmpty() -> str(R.string.no_tv)
                fresh.isEmpty() -> str(R.string.no_new_device)
                else -> str(R.string.new_devices, fresh.size)
            }
            fresh.forEach { tv ->
                results.addView(Button(context).apply {
                    text = "${tv.name}  -  ${tv.ip}"
                    setOnClickListener { ipField.setText(tv.ip); connect(tv.ip) }
                })
            }
        }, {
            button.isEnabled = true
            status.text = str(R.string.scan_error, it)
        })
    }

    private fun connect(ip: String, byUser: Boolean = true) {
        if (ip.isEmpty()) {
            status.text = str(R.string.enter_ip)
            return
        }
        status.text = str(R.string.connecting)
        host.runTask({ host.control.connect(ip) }, { model ->
            prefs.edit().putString(KEY_IP, ip).apply()
            tvs.addIfMissing(ip, model)
            ipField.setText(ip)
            showSaved()
            val mode = if (host.control.paired) "\n" + str(R.string.paired_mode) else ""
            status.text = str(R.string.connected_to, model, ip) + mode
            host.showRemote()
        }, {
            status.text = str(R.string.connect_failed, it)
            if (byUser) offerOptions(ip)
        })
    }

    private fun offerOptions(ip: String) {
        AlertDialog.Builder(context)
            .setTitle(str(R.string.adb_failed_title))
            .setMessage(str(R.string.adb_failed_message))
            .setPositiveButton(str(R.string.pair_short)) { _, _ -> pair(ip) }
            .setNeutralButton(str(R.string.how_to_adb)) { _, _ -> showGuide(ip) }
            .setNegativeButton(str(R.string.dialog_cancel), null)
            .show()
    }

    private fun showGuide(ip: String) {
        val name = names[ip] ?: tvs.list().firstOrNull { it.ip == ip }?.name.orEmpty()
        AlertDialog.Builder(context)
            .setTitle(str(R.string.how_to_adb))
            .setMessage(AdbGuide.steps(name))
            .setPositiveButton(str(R.string.ok), null)
            .show()
    }

    private fun pair(ip: String) {
        if (ip.isEmpty()) {
            status.text = str(R.string.enter_ip)
            return
        }
        status.text = str(R.string.pairing_starting)
        val pairing = Pairing(ip, prefs)
        host.runTask({
            try {
                pairing.start()
            } catch (e: Exception) {
                pairing.close()
                throw e
            }
        }, { askCode(ip, pairing) }, { status.text = str(R.string.pairing_start_failed, it) })
    }

    private fun askCode(ip: String, pairing: Pairing) {
        status.text = str(R.string.enter_code)
        val field = EditText(context).apply { hint = str(R.string.code_hint); isSingleLine = true }
        AlertDialog.Builder(context)
            .setTitle(str(R.string.code_title))
            .setView(field)
            .setCancelable(false)
            .setPositiveButton(str(R.string.pair)) { _, _ ->
                val code = field.text.toString().trim()
                host.runTask({ pairing.finish(code) }, { connect(ip) }, { status.text = str(R.string.pairing_failed, it) })
            }
            .setNegativeButton(str(R.string.dialog_cancel)) { _, _ -> host.runTask({ pairing.close() }, {}, {}) }
            .show()
    }

    private fun showSaved() {
        saved.removeAllViews()
        val known = tvs.list()
        if (known.isEmpty()) return
        saved.addView(TextView(context).apply { text = str(R.string.saved_tvs) })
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
            .setPositiveButton(str(R.string.save)) { _, _ ->
                val name = field.text.toString().trim()
                if (name.isNotEmpty()) tvs.save(tv.ip, name)
                showSaved()
            }
            .setNeutralButton(str(R.string.delete)) { _, _ -> tvs.remove(tv.ip); showSaved() }
            .setNegativeButton(str(R.string.dialog_cancel), null)
            .show()
    }

    private companion object {
        const val KEY_IP = "lastIp"
    }
}
