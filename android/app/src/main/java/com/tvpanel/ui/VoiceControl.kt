package com.tvpanel.ui

import android.app.AlertDialog
import com.tvpanel.MainActivity
import com.tvpanel.R
import com.tvpanel.data.Apps
import com.tvpanel.data.VoiceAction
import com.tvpanel.data.VoiceCommands
import com.tvpanel.str

/** Mikrofonla söylenen komutu TV'ye uygular. */
class VoiceControl(private val host: MainActivity, private val apps: Apps, private val onDone: () -> Unit) {
    fun listen() {
        if (host.control.ip.isEmpty()) return host.toast(str(R.string.connect_first))
        host.listen(str(R.string.voice_prompt)) { heard -> run(heard) }
    }

    fun showHelp() {
        AlertDialog.Builder(host)
            .setTitle(str(R.string.voice_help_title))
            .setMessage(str(R.string.voice_help))
            .setPositiveButton(str(R.string.ok), null)
            .show()
    }

    /** Tanıma birkaç seçenek döner; anlaşılan ilki uygulanır. */
    private fun run(heard: List<String>) {
        val match = heard.firstNotNullOfOrNull { sentence -> VoiceCommands.parse(sentence)?.let { sentence to it } }
            ?: return host.toast(str(R.string.voice_unknown, heard.firstOrNull().orEmpty()))
        val (sentence, action) = match
        host.runTask({ apply(action) }, { host.toast(sentence); onDone() }, { host.toast(it) })
    }

    private fun apply(action: VoiceAction) {
        when (action) {
            is VoiceAction.Keys -> action.codes.forEach { host.control.key(it) }
            is VoiceAction.OpenApp -> open(action.name)
        }
    }

    private fun open(name: String) {
        if (host.control.paired) {
            // Eşleştirmede uygulama listesi yok; yalnızca adresi bilinen uygulamalar açılır.
            val link = LINKS[name] ?: throw IllegalStateException(str(R.string.voice_app_paired))
            return host.control.openLink(link)
        }
        val app = apps.list().firstOrNull {
            VoiceCommands.normalize(it.label).replace(" ", "").contains(name)
        } ?: throw IllegalStateException(str(R.string.voice_app_missing, name))
        apps.launch(app.pkg)
    }

    private companion object {
        val LINKS = mapOf(
            "youtube" to "https://www.youtube.com",
            "netflix" to "https://www.netflix.com/browse",
        )
    }
}
