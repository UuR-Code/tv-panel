package com.tvpanel.ui

import com.tvpanel.str
import com.tvpanel.R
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

    private val status = TextView(host).apply { text = str(R.string.packages_intro) }
    private val filter = EditText(host).apply { hint = str(R.string.search_package); isSingleLine = true }
    private val onlyDisabled = CheckBox(host).apply { text = str(R.string.only_disabled) }
    private val list = ListView(host).apply { choiceMode = ListView.CHOICE_MODE_MULTIPLE }

    init {
        orientation = VERTICAL
        setPadding(24, 8, 24, 8)
        addView(row(button(str(R.string.list)) { load() }, button(str(R.string.undo_last)) { undo() }))
        addView(button(str(R.string.preset_sony)) { applyPreset() })
        addView(filter)
        addView(onlyDisabled)
        addView(status)
        addView(list, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(row(button(str(R.string.disable_selected)) { change(true) }, button(str(R.string.enable_selected)) { change(false) }))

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
        val summary = str(R.string.package_summary, found.size, found.count { it.disabled })
        status.text = if (message == null) summary else "$message $summary"
    }

    private fun refresh() {
        val query = filter.text.toString().trim()
        shown = all.filter { it.name.contains(query, true) && (!onlyDisabled.isChecked || it.disabled) }
        val labels = shown.map { if (it.disabled) str(R.string.disabled_item, it.name) else it.name }
        list.adapter = ArrayAdapter(context, android.R.layout.simple_list_item_multiple_choice, labels)
        shown.forEachIndexed { index, pkg -> list.setItemChecked(index, pkg.name in checked) }
    }

    private fun change(disable: Boolean) {
        if (!isCurrent()) return
        val names = all.filter { it.name in checked && it.disabled != disable }.map { it.name }
        if (names.isEmpty()) return host.toast(str(R.string.nothing_selected))
        confirmChange(names, disable)
    }

    private fun applyPreset() {
        if (!isCurrent()) return
        val names = all.filter { !it.disabled && it.name in Presets.SONY }.map { it.name }
        if (names.isEmpty()) return host.toast(str(R.string.preset_done))
        confirmChange(names, true)
    }

    private fun confirmChange(names: List<String>, disable: Boolean) {
        confirm(str(if (disable) R.string.confirm_disable else R.string.confirm_enable, names.size, names.joinToString("\n"))) {
            run({ packages.setDisabled(names, disable) }) { done -> load(str(if (disable) R.string.done_disable else R.string.done_enable, done, names.size)) }
        }
    }

    private fun undo() {
        if (!isCurrent()) return
        run({ packages.lastBatch() }) { entries ->
            if (entries.isEmpty()) return@run host.toast(str(R.string.nothing_to_undo))
            val lines = entries.joinToString("\n") { str(if (it.disabled) R.string.undo_enable else R.string.undo_disable, it.pkg) }
            confirm(str(R.string.confirm_undo, lines)) {
                run({ packages.undoLast() }) { done -> load(str(R.string.undone, done)) }
            }
        }
    }

    /** Liste, şu an bağlı TV'ye ait olmalı. */
    private fun isCurrent(): Boolean {
        val current = host.adb.isConnected && loadedIp == host.adb.ip
        if (!current) host.toast(str(R.string.press_list))
        return current
    }

    private fun confirm(message: String, action: () -> Unit) {
        AlertDialog.Builder(context)
            .setMessage(message)
            .setPositiveButton(str(R.string.dialog_continue)) { _, _ -> action() }
            .setNegativeButton(str(R.string.dialog_cancel), null)
            .show()
    }

    private fun <T> run(task: () -> T, onDone: (T) -> Unit) {
        setBusy(true)
        status.text = str(R.string.working)
        host.runTask(task, { setBusy(false); status.text = ""; onDone(it) }, { setBusy(false); status.text = str(R.string.error, it) })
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
