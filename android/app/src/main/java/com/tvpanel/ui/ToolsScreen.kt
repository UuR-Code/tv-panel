package com.tvpanel.ui

import com.tvpanel.str
import com.tvpanel.R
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
            addView(button(str(R.string.tv_info)) { showInfo() })
            addView(button(str(R.string.take_screenshot)) { screenshot() })
            addView(button(str(R.string.free_space)) { run({ maintenance.freeSpace() }) { status.text = it } })
            addView(button(str(R.string.clear_caches)) { clearCaches() })
            addView(button(str(R.string.install_apk)) { host.pickApk { install(it) } })
            addView(button(str(R.string.set_home)) { setHome() })
            addView(button(str(R.string.restore_home)) { restoreHome() })
            addView(button(str(R.string.reboot_tv)) { reboot() })
            addView(status)
            addView(preview)
        })
    }

    private fun showInfo() = run({
        fun prop(name: String) = host.adb.shell("getprop $name")
        val list = packages.list()
        str(
            R.string.tv_info_text, prop("ro.product.model"), prop("ro.product.manufacturer"),
            prop("ro.build.version.release"), prop("ro.build.version.sdk"), prop("ro.product.cpu.abi"),
            list.size, list.count { it.disabled },
        )
    }) { status.text = it }

    private fun screenshot() = run({
        val shot = File(host.cacheDir, "ekran.png")
        try {
            maintenance.screenshot(shot)
            val bitmap = BitmapFactory.decodeFile(shot.path) ?: throw IllegalStateException(str(R.string.image_failed))
            bitmap to Gallery.save(host, shot)
        } finally {
            shot.delete()
        }
    }) { (bitmap, place) ->
        preview.setImageBitmap(bitmap)
        status.text = str(R.string.saved_to, place)
    }

    private fun clearCaches() {
        if (!host.adb.isConnected) return host.toast(str(R.string.connect_first))
        confirm(str(R.string.confirm_caches)) {
            run({
                val before = maintenance.freeSpace()
                maintenance.clearCaches()
                str(R.string.before_after, before, maintenance.freeSpace())
            }) { status.text = it }
        }
    }

    private fun install(uri: Uri) = run({
        val apk = File(host.cacheDir, "kurulacak.apk")
        try {
            val source = host.contentResolver.openInputStream(uri) ?: throw IllegalStateException(str(R.string.file_failed))
            source.use { input -> apk.outputStream().use { input.copyTo(it) } }
            host.adb.install(apk)
        } finally {
            apk.delete()
        }
    }) { status.text = str(R.string.installed) }

    private fun setHome() = run({ packages.homeCandidates() }) { found ->
        when {
            found.isEmpty() -> status.text = str(R.string.no_other_home)
            found.size == 1 -> confirmHome(found[0])
            else -> AlertDialog.Builder(context)
                .setTitle(str(R.string.which_home))
                .setItems(found.toTypedArray()) { _, index -> confirmHome(found[index]) }
                .show()
        }
    }

    private fun confirmHome(name: String) {
        confirm(str(R.string.confirm_home, name)) {
            run({ packages.disableHome(name) }) { status.text = if (it) str(R.string.home_changed) else str(R.string.disable_failed) }
        }
    }

    private fun restoreHome() = run({ packages.restoreHome() }) {
        status.text = if (it.isEmpty()) str(R.string.no_old_home) else str(R.string.enabled_list, it.joinToString())
    }

    private fun reboot() {
        if (!host.adb.isConnected) return host.toast(str(R.string.connect_first))
        confirm(str(R.string.confirm_reboot)) {
            run({
                host.adb.shell("(sleep 1; reboot) >/dev/null 2>&1 &")
                host.adb.disconnect()
            }) { status.text = str(R.string.rebooting) }
        }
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
}
