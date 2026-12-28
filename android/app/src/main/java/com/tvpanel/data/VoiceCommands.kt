package com.tvpanel.data

import java.util.Locale

sealed class VoiceAction {
    /** Sırayla gönderilecek Android tuş kodları. */
    data class Keys(val codes: List<Int>) : VoiceAction()

    /** Adı söylenen uygulamayı aç. */
    data class OpenApp(val name: String) : VoiceAction()
}

/** Söylenen Türkçe ya da İngilizce cümleyi komuta çevirir; anlaşılmazsa null. */
object VoiceCommands {
    private const val DEFAULT_VOLUME_STEPS = 2
    private const val MAX_VOLUME_STEPS = 20

    private val NUMBERS = listOf(
        listOf("sifir", "zero"), listOf("bir", "one"), listOf("iki", "two"), listOf("uc", "three"),
        listOf("dort", "four"), listOf("bes", "five"), listOf("alti", "six"), listOf("yedi", "seven"),
        listOf("sekiz", "eight"), listOf("dokuz", "nine"), listOf("ten"),
    )

    fun parse(sentence: String): VoiceAction? {
        val words = normalize(sentence).split(Regex("[^a-z0-9+]+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return null
        val text = words.joinToString(" ")
        fun has(vararg options: String) = words.any { it in options }
        fun starts(vararg prefixes: String) = words.any { word -> prefixes.any { word.startsWith(it) } }
        fun phrase(vararg options: String) = options.any { " $text ".contains(" $it ") }

        // Ses
        if (has("sessiz", "mute", "unmute") || phrase("sesi kapat", "ses kapat")) return keys(164)
        if (has("ses", "sesi", "volume", "sound") || has("louder", "quieter")) {
            val steps = (number(words) ?: DEFAULT_VOLUME_STEPS).coerceIn(1, MAX_VOLUME_STEPS)
            return when {
                starts("kis", "azalt", "dusur") || has("down", "lower", "quieter", "decrease") -> VoiceAction.Keys(List(steps) { 25 })
                starts("ac", "artir", "arttir", "yukselt") || has("up", "raise", "louder", "increase") -> VoiceAction.Keys(List(steps) { 24 })
                else -> null
            }
        }

        // Kanal
        if (starts("kanal", "channel")) {
            if (has("onceki", "previous", "geri", "down")) return keys(167)
            // "bir sonraki kanal" 1 numaralı kanal sanılmasın.
            if (has("sonraki", "next")) return keys(166)
            val channel = words.firstNotNullOfOrNull { it.toIntOrNull() } ?: number(words)
            if (channel != null && channel in 0..9999) return VoiceAction.Keys(channel.toString().map { 7 + (it - '0') })
            if (has("ileri", "up", "change") || starts("degis")) return keys(166)
            return null
        }

        // Televizyon
        if (phrase("tv kapat", "tv yi kapat", "televizyonu kapat", "televizyon kapat", "turn off", "kapat")) return keys(223)
        if (phrase("tv ac", "tv yi ac", "televizyonu ac", "televizyon ac", "turn on", "uyan")) return keys(224)

        // Gezinme ve oynatma
        if (phrase("ana ekran", "ana sayfa", "home", "go home")) return keys(3)
        when (text) {
            "geri", "geri git", "back", "go back" -> return keys(4)
            "tamam", "sec", "ok", "okay", "select" -> return keys(23)
            "yukari", "up" -> return keys(19)
            "asagi", "down" -> return keys(20)
            "sol", "sola", "left" -> return keys(21)
            "sag", "saga", "right" -> return keys(22)
            "durdur", "duraklat", "dur", "pause", "stop" -> return keys(127)
            "oynat", "devam", "devam et", "baslat", "play", "resume" -> return keys(126)
        }

        // Uygulama: "youtube ac", "open netflix"
        val name = when {
            words.size > 1 && words.first() in listOf("open", "launch") -> words.drop(1)
            words.size > 1 && words.last() == "ac" -> words.dropLast(1)
            else -> return null
        }
        return VoiceAction.OpenApp(name.joinToString(""))
    }

    /** Karşılaştırma için: küçük harf, Türkçe harfler sade, "YouTube'u" gibi ekler atılmış. */
    fun normalize(value: String): String = value
        .replace('İ', 'i')
        .lowercase(Locale.ROOT)
        .replace('ç', 'c').replace('ğ', 'g').replace('ı', 'i').replace('ö', 'o').replace('ş', 's').replace('ü', 'u')
        .replace(Regex("(?<=youtube|netflix|spotify)['’][a-z]+"), "")

    private fun keys(vararg codes: Int) = VoiceAction.Keys(codes.toList())

    private fun number(words: List<String>): Int? = words.firstNotNullOfOrNull { word ->
        word.toIntOrNull() ?: NUMBERS.indexOfFirst { word in it }.takeIf { it >= 0 }
    }
}
