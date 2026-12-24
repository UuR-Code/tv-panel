package com.tvpanel.ui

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

private val SECTIONS: List<Pair<String, List<List<Key?>>>> = listOf(
    "Güç" to listOf(
        listOf(Key("Güç", 26, RED), Key("Uyku", 223), Key("Uyandır", 224)),
        listOf(Key("Giriş", 178), Key("TV", 170), Key("Rehber", 172)),
        listOf(Key("Ayarlar", 176), Key("Bilgi", 165), Key("Altyazı", 175)),
    ),
    "Yön" to listOf(
        listOf(null, Key("▲", 19), null),
        listOf(Key("◀", 21), Key("OK", 23, BLUE), Key("▶", 22)),
        listOf(null, Key("▼", 20), null),
        listOf(Key("Geri", 4), Key("Home", 3), Key("Menü", 82)),
    ),
    "Ses ve kanal" to listOf(
        listOf(Key("Ses +", 24), Key("Sessiz", 164), Key("Kanal +", 166)),
        listOf(Key("Ses -", 25), null, Key("Kanal -", 167)),
    ),
    "Medya" to listOf(
        listOf(Key("Geri sar", 89), Key("Oynat/Dur", 85), Key("İleri sar", 90)),
        listOf(Key("Önceki", 88), Key("Durdur", 86), Key("Sonraki", 87)),
    ),
    "Rakamlar" to listOf(
        listOf(Key("1", 8), Key("2", 9), Key("3", 10)),
        listOf(Key("4", 11), Key("5", 12), Key("6", 13)),
        listOf(Key("7", 14), Key("8", 15), Key("9", 16)),
        listOf(null, Key("0", 7), null),
    ),
    "Renkli tuşlar" to listOf(
        listOf(Key("Kırmızı", 183, RED), Key("Yeşil", 184, GREEN), Key("Sarı", 185, YELLOW), Key("Mavi", 186, BLUE)),
    ),
    "Diğer" to listOf(
        listOf(Key("Arama", 84), Key("Asistan", 219), Key("Son uyg.", 187)),
        listOf(Key("Enter", 66), Key("Sil", 67), Key("Üst menü", 226)),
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
    private val favoriteRows = LinearLayout(host).apply { orientation = LinearLayout.VERTICAL }

    init {
        val column = LinearLayout(host).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 8, 24, 48)
        }
        column.addView(statusLine)
        column.addView(favoriteRows)
        SECTIONS.forEach { (title, rows) ->
            column.addView(TextView(host).apply { text = title; setTextColor(Color.GRAY); setPadding(8, 32, 0, 8) })
            if (title == "Yön") column.addView(touchPad())
            rows.forEach { column.addView(row(it)) }
        }
        column.addView(textSender())
        addView(column)
        refreshFavorites()
    }

    fun refreshStatus() {
        if (statusPending) return
        if (host.control.ip.isEmpty()) {
            statusLine.text = "Bağlı değil."
            return
        }
        statusPending = true
        host.runTask({ host.control.status() }, { statusPending = false; statusLine.text = it }, {
            statusPending = false
            statusLine.text = "TV'ye ulaşılamıyor. Yenilemek için dokun."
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
        val field = EditText(host).apply { hint = "TV'ye yazılacak metin"; isSingleLine = true }
        val button = Button(host).apply {
            text = "Metni gönder"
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
