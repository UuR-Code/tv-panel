package com.tvpanel.ui

import com.tvpanel.str
import com.tvpanel.R
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.HapticFeedbackConstants
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Space
import android.widget.TextView
import com.tvpanel.MainActivity
import com.tvpanel.data.Apps
import com.tvpanel.data.Favorites

/** code = Android keycode; null tuş boşluk bırakır. */
private data class Key(val label: String, val code: Int, val color: Int? = null)

private val RED = Color.rgb(200, 60, 60)
private val GREEN = Color.rgb(60, 140, 70)
private val YELLOW = Color.rgb(190, 160, 30)
private val BLUE = Color.rgb(60, 110, 200)

private fun sections(): List<Pair<String, List<List<Key?>>>> = listOf(
    str(R.string.section_volume) to listOf(
        listOf(Key(str(R.string.key_vol_up), 24), Key(str(R.string.key_power), 26, RED), Key(str(R.string.key_ch_up), 166)),
        listOf(Key(str(R.string.key_vol_down), 25), Key(str(R.string.key_mute), 164), Key(str(R.string.key_ch_down), 167)),
    ),
    str(R.string.section_direction) to listOf(
        listOf(null, Key("▲", 19), null),
        listOf(Key("◀", 21), Key("OK", 23, BLUE), Key("▶", 22)),
        listOf(null, Key("▼", 20), null),
        listOf(Key(str(R.string.key_back), 4), Key("Home", 3), Key(str(R.string.key_menu), 82)),
    ),
    str(R.string.section_media) to listOf(
        listOf(Key(str(R.string.key_rewind), 89), Key(str(R.string.key_play), 85), Key(str(R.string.key_forward), 90)),
        listOf(Key(str(R.string.key_previous), 88), Key(str(R.string.key_stop), 86), Key(str(R.string.key_next), 87)),
    ),
    str(R.string.section_power) to listOf(
        listOf(Key(str(R.string.key_sleep), 223), Key(str(R.string.key_wake), 224), Key(str(R.string.key_input), 178)),
        listOf(Key("TV", 170), Key(str(R.string.key_guide), 172), Key(str(R.string.key_settings), 176)),
        listOf(Key(str(R.string.key_info), 165), null, Key(str(R.string.key_subtitles), 175)),
    ),
    str(R.string.section_numbers) to listOf(
        listOf(Key("1", 8), Key("2", 9), Key("3", 10)),
        listOf(Key("4", 11), Key("5", 12), Key("6", 13)),
        listOf(Key("7", 14), Key("8", 15), Key("9", 16)),
        listOf(null, Key("0", 7), null),
    ),
    str(R.string.section_colors) to listOf(
        listOf(Key(str(R.string.key_red), 183, RED), Key(str(R.string.key_green), 184, GREEN), Key(str(R.string.key_yellow), 185, YELLOW), Key(str(R.string.key_blue), 186, BLUE)),
    ),
    str(R.string.section_other) to listOf(
        listOf(Key(str(R.string.key_search), 84), Key(str(R.string.key_assistant), 219), Key(str(R.string.key_recents), 187)),
        listOf(Key("Enter", 66), Key(str(R.string.key_backspace), 67), Key(str(R.string.key_top_menu), 226)),
    ),
)

/** Basılınca durum satırının yenileneceği tuşlar: güç, uyku, uyandır, ses. */
private val STATUS_KEYS = setOf(26, 223, 224, 24, 25, 164)

/** Gruplanmış kumanda ve metin gönderme. */
class RemoteScreen(private val host: MainActivity) : ScrollView(host) {
    private val apps = Apps(host.adb)
    private val favorites = Favorites(host)
    private val statusLine = TextView(host).apply {
        textSize = 16f
        setPadding(8, 16, 8, 8)
        setOnClickListener { refreshStatus() }
    }
    private var statusPending = false
    private val voice = VoiceControl(host, apps) { refreshStatus() }
    private val favoriteRows = LinearLayout(host).apply { orientation = LinearLayout.VERTICAL }

    init {
        val column = LinearLayout(host).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 8, 24, 48)
        }
        column.addView(statusLine)
        column.addView(voiceRow())
        column.addView(favoriteRows)
        sections().forEach { (title, rows) ->
            column.addView(TextView(host).apply { text = title; setTextColor(Color.GRAY); setPadding(8, 32, 0, 8) })
            rows.forEach { column.addView(row(it)) }
            if (title == str(R.string.section_direction)) column.addView(touchPad())
        }
        column.addView(textSender())
        addView(column)
        refreshFavorites()
    }

    /** Sesli komut tuşu ve örnek komutları gösteren soru işareti. */
    private fun voiceRow() = LinearLayout(host).apply {
        val main = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 5f)
        addView(styled(str(R.string.voice_button), BLUE) { voice.listen() }, main.apply { setMargins(6, 6, 6, 6) })
        val help = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        addView(styled("?", null) { voice.showHelp() }, help.apply { setMargins(6, 6, 6, 6) })
    }

    fun refreshStatus() {
        if (statusPending) return
        if (host.control.ip.isEmpty()) {
            statusLine.text = str(R.string.not_connected)
            return
        }
        statusPending = true
        host.runTask({ host.control.status() }, { statusPending = false; statusLine.text = it }, {
            statusPending = false
            statusLine.text = str(R.string.tv_unreachable)
        })
    }

    fun refreshFavorites() {
        favoriteRows.removeAllViews()
        favorites.list().chunked(3).forEach { chunk ->
            val line = LinearLayout(host)
            repeat(3) { index ->
                val app = chunk.getOrNull(index)
                val view = if (app == null) Space(host) else styled(app.label, null) {
                    host.runTask({ apps.launch(app.pkg) }, {}, { host.toast(it) })
                }
                val params = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                line.addView(view, params.apply { setMargins(6, 6, 6, 6) })
            }
            favoriteRows.addView(line)
        }
    }

    private fun row(keys: List<Key?>) = LinearLayout(host).apply {
        keys.forEach { key ->
            val view = if (key == null) Space(host) else button(key)
            val params = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(view, params.apply { setMargins(6, 6, 6, 6) })
        }
    }

    private fun button(key: Key) = styled(key.label, key.color) {
        send(key.code)
        if (key.code in STATUS_KEYS) refreshStatus()
    }

    private fun styled(label: String, color: Int?, onClick: () -> Unit) = Button(host).apply {
        text = label
        isAllCaps = false
        minHeight = 144
        setTextColor(Color.WHITE)
        val shape = GradientDrawable().apply {
            setColor(color ?: Color.rgb(58, 58, 66))
            cornerRadius = 36f
        }
        background = RippleDrawable(ColorStateList.valueOf(Color.argb(90, 255, 255, 255)), shape, null)
        stateListAnimator = null
        setOnClickListener {
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            onClick()
        }
    }

    private fun touchPad() = TouchPad(host) { send(it) }.apply {
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 520)
    }

    private fun textSender(): LinearLayout {
        val field = EditText(host).apply { hint = str(R.string.text_hint); isSingleLine = true }
        val button = Button(host).apply {
            text = str(R.string.send_text)
            setOnClickListener {
                val value = field.text.toString()
                if (value.isNotEmpty()) host.runTask({ host.control.text(value) }, {}, { host.toast(it) })
            }
        }
        return LinearLayout(host).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 32, 0, 0)
            addView(field)
            addView(button)
        }
    }

    private fun send(code: Int) {
        host.runTask({ host.control.key(code) }, {}, { host.toast(it) })
    }
}
