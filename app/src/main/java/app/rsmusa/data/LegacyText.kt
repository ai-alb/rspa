package app.rsmusa.data

import java.nio.charset.Charset

/**
 * Reads a words file that may be in an older encoding. There is no label in such a file, so each
 * likely one is tried, and the one that gives the most everyday letters of its language wins.
 * A guess: text read this way is shown, never written back.
 */
object LegacyText {
    /** The text, and whether the bytes were UTF-8 (or UTF-16). */
    data class Read(val text: String, val unicode: Boolean)

    private const val SIMPLIFIED = "的一是在不了有和人这中大为上个国我以要他时来用们生到作地于出就分对成会可主发年动同工也能下过子说种面而方后多定行学法所民得经"
    private const val TRADITIONAL = "這個們來時說會對過還愛裡麼樣後點開關聽見夢風邊誰讓實現從當為與無"
    private const val SUNG = "爱你心想情梦天风雨花夜思念走看听再见留"
    private const val HANGUL = "이다는에하고가지아나그대서리도한사을어내너의해기로수니라자마"
    private val chinese = (SIMPLIFIED + TRADITIONAL + SUNG).toHashSet()
    private val korean = HANGUL.toHashSet()
    private val kana = '\u3041'..'\u30FF'
    private val names = listOf("GB18030", "Big5", "windows-31j", "EUC-KR")

    /** Below this share of everyday letters no East Asian reading is believed. */
    private const val BELIEVED = 0.2

    fun read(bytes: ByteArray): Read {
        val utf16 = bytes.size >= 2 &&
            ((bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) ||
                (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()))
        if (utf16) return Read(clean(String(bytes, Charsets.UTF_16)), true)
        val utf8 = String(bytes, Charsets.UTF_8)
        val bad = utf8.count { it == '\uFFFD' }
        // A stray broken byte in a UTF-8 file must not turn the whole file into something else.
        if (bad == 0 || utf8.count { it.code > 0x7F && it != '\uFFFD' } > bad * 4) {
            return Read(clean(utf8), true)
        }
        val best = names.mapNotNull { decode(bytes, it) }.filter(::plausible).map { it to score(it) }.maxByOrNull { it.second }
        val text = best?.takeIf { it.second >= BELIEVED }?.first
            ?: decode(bytes, "windows-1252") ?: utf8
        return Read(clean(text), false)
    }

    private fun clean(text: String) = text.removePrefix("\uFEFF")

    private fun decode(bytes: ByteArray, name: String): String? = try {
        String(bytes, Charset.forName(name))
    } catch (e: IllegalArgumentException) {
        null
    }

    /**
     * East Asian writing comes in runs. A Western file misread this way has lone odd letters
     * among plain ones, or bytes that fit no letter.
     */
    private fun plausible(text: String): Boolean {
        var all = 0
        var joined = 0
        var broken = 0
        for ((i, c) in text.withIndex()) {
            if (c == '\uFFFD') broken++
            if (c.code <= 0x7F || !(c.isLetter() || c == '\uFFFD')) continue
            all++
            if (beside(text, i - 1) || beside(text, i + 1)) joined++
        }
        return all > 0 && joined * 2 >= all && broken * 50 <= text.length
    }

    private fun beside(text: String, i: Int): Boolean {
        val c = text.getOrNull(i) ?: return false
        return c.code > 0x7F && c != '\uFFFD'
    }

    private fun score(text: String): Double {
        var all = 0
        var known = 0
        for (c in text) {
            if (c.code <= 0x7F || !(c.isLetter() || c == '\uFFFD')) continue
            all++
            if (c in chinese || c in kana || c in korean) known++
        }
        return if (all == 0) 0.0 else known.toDouble() / all
    }
}
