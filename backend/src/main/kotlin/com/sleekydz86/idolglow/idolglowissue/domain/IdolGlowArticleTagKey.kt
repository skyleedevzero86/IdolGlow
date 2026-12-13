package com.sleekydz86.idolglow.idolglowissue.domain

import java.text.Normalizer
import java.util.Locale

object IdolGlowArticleTagKey {
    private const val KATAKANA_START = 0x30A1
    private const val KATAKANA_END = 0x30F6
    private const val KATAKANA_TO_HIRAGANA = 0x60
    private const val SMALL_KANA = "ぁぃぅぇぉっゃゅょゎゕゖ"
    private const val LARGE_KANA = "あいうえおつやゆよわかけ"
    private val LETTER_REPLACEMENTS =
        mapOf('ß' to "ss", 'æ' to "ae", 'œ' to "oe", 'ø' to "o", 'đ' to "d", 'ł' to "l", 'ħ' to "h", 'ς' to "σ")
    private const val KANA_VOICING_MARKS = "\u3099\u309A"
    private val IGNORED_MARK_BLOCKS =
        setOf(
            Character.UnicodeBlock.COMBINING_DIACRITICAL_MARKS,
            Character.UnicodeBlock.COMBINING_DIACRITICAL_MARKS_EXTENDED,
            Character.UnicodeBlock.COMBINING_DIACRITICAL_MARKS_SUPPLEMENT,
            Character.UnicodeBlock.COMBINING_MARKS_FOR_SYMBOLS,
            Character.UnicodeBlock.COMBINING_HALF_MARKS,
        )

    fun of(tagName: String): String {
        val decomposed = Normalizer.normalize(tagName.trim(), Normalizer.Form.NFKD).lowercase(Locale.ROOT)
        val key = StringBuilder(decomposed.length)
        decomposed
            .filterNot(::isIgnoredMark)
            .forEach { key.append(LETTER_REPLACEMENTS[it] ?: largeHiragana(it).toString()) }
        return key.toString()
    }

    private fun isIgnoredMark(letter: Char): Boolean =
        letter in KANA_VOICING_MARKS || Character.UnicodeBlock.of(letter) in IGNORED_MARK_BLOCKS

    private fun largeHiragana(letter: Char): Char {
        val hiragana = if (letter.code in KATAKANA_START..KATAKANA_END) letter - KATAKANA_TO_HIRAGANA else letter
        val small = SMALL_KANA.indexOf(hiragana)
        return if (small < 0) hiragana else LARGE_KANA[small]
    }
}
