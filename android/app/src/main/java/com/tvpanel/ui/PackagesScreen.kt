package com.tvpanel.ui

import android.app.AlertDialog
import android.text.Editable
import android.text.TextWatcher
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import com.tvpanel.MainActivity
import com.tvpanel.data.Journal
import com.tvpanel.data.Packages
import com.tvpanel.data.Pkg
import com.tvpanel.data.Presets

/** Paket listesi: kapat, aç, hazır temizlik, geri al. */
class PackagesScreen(private val host: MainActivity) : LinearLayout(host) {
    private val packages = Packages(host.adb, Journal(host.filesDir))
    private var all = emptyList<Pkg>()
    private var shown = emptyList<Pkg>()
    private var loadedIp = ""
    private val checked = mutableSetOf<String>()
    private val buttons = mutableListOf<Button>()

    private val status = TextView(host).apply { text = "Önce bağlanın, sonra listeleyin." }
    private val filter = EditText(host).apply { hint = "Paket ara"; isSingleLine = true }
    private val onlyDisabled = CheckBox(host).apply { text = "Yalnızca kapalılar" }
    private val list = ListView(host).apply { choiceMode = ListView.CHOICE_MODE_MULTIPLE }

    init {
        orientation = VERTICAL
        setPadding(24, 8, 24, 8)
        addView(row(button("Listele") { load() }, button("Son işlemi geri al") { undo() }))
        addView(button(Presets.SONY_TITLE) { applyPreset() })
        addView(filter)
        addView(onlyDisabled)
        addView(status)
        addView(list, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(row(button("Seçilenleri kapat") { change(true) }, button("Seçilenleri aç") { change(false) }))

        onlyDisabled.setOnCheckedChangeListener { _, _ -> refresh() }
        filter.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = refresh()
            override fun afterTextChanged(s: Editable?) {}
        })
        list.setOnItemClickListener { _, _, position, _ ->
            val name = shown[position].name
            if (list.isItemChecked(position)) checked.add(name) else checked.remove(name)
        }
    }

    private fun load(message: String? = null) = run({ host.adb.ip to packages.list() }) { (ip, found) ->
        loadedIp = ip
        all = found
        checked.clear()
        refresh()
        val summary = "${found.size} paket, ${found.count { it.disabled }} kapalı"
        status.text = if (message == null) summary else "$message $summary"
    }

    private fun refresh() {
        val query = filter.text.toString().trim()
        shown = all.filter { it.name.contains(query, true) && (!onlyDisabled.isChecked || it.disabled) }
        val labels = shown.map { if (it.disabled) "[kapalı] ${it.name}" else it.name }
        list.adapter = ArrayAdapter(context, android.R.layout.simple_list_item_multiple_choice, labels)
        shown.forEachIndexed { index, pkg -> list.setItemChecked(index, pkg.name in checked) }
    }

    private fun change(disable: Boolean) {
        if (!isCurrent()) return
        val names = all.filter { it.name in checked && it.disabled != disable }.map { it.name }
        if (names.isEmpty()) return host.toast("Uygun seçili paket yok.")
        confirmChange(names, disable)
    }

    private fun applyPreset() {
        if (!isCurrent()) return
        val names = all.filter { !it.disabled && it.name in Presets.SONY }.map { it.name }
        if (names.isEmpty()) return host.toast("Bu TV'de kapatılacak paket kalmadı.")
        confirmChange(names, true)
    }

    private fun confirmChange(names: List<String>, disable: Boolean) {
        val verb = if (disable) "kapatılacak" else "açılacak"
        confirm("${names.size} paket $verb (silinmez, geri alınabilir):\n\n${names.joinToString("\n")}") {
            run({ packages.setDisabled(names, disable) }) { done -> load("$done/${names.size} paket $verb olarak işlendi.") }
        }
    }

    private fun undo() {
        if (!isCurrent()) return
        run({ packages.lastBatch() }) { entries ->
            if (entries.isEmpty()) return@run host.toast("Geri alınacak işlem yok.")
            val lines = entries.joinToString("\n") { (if (it.disabled) "aç: " else "kapat: ") + it.pkg }
            confirm("Son işlem geri alınacak:\n\n$lines") {
                run({ packages.undoLast() }) { done -> load("$done paket geri alındı.") }
            }
        }
    }

    /** Liste, şu an bağlı TV'ye ait olmalı. */
    private fun isCurrent(): Boolean {
        val current = host.adb.isConnected && loadedIp == host.adb.ip
        if (!current) host.toast("Önce 'Listele'ye basın.")
        return current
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

    private fun row(vararg views: Button) = LinearLayout(host).apply {
        views.forEach { addView(it, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)) }
    }
}
