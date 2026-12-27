package com.dmsadjt.kotoba.ocr

import com.atilika.kuromoji.ipadic.Token
import com.atilika.kuromoji.ipadic.Tokenizer

/** [writtenOnly]: match how the entry is written, not how it is read. */
data class LookupCandidate(val text: String, val writtenOnly: Boolean)

/** [reading] is how the word is read in its sentence (hiragana), when known. */
data class WordAtPosition(val candidates: List<LookupCandidate>, val reading: String?)

class JapaneseNormalizer {
    private val tokenizer = Tokenizer()

    /** Up to 3 content words from a whole text, in dictionary form. */
    fun extractLookupCandidates(raw: String): List<String> =
        tokenizer.tokenize(raw)
            .filter { it.partOfSpeechLevel1 in CONTENT_WORDS && it.partOfSpeechLevel2 !in DEPENDENT }
            .map { it.dictionaryForm() }
            .filter { JAPANESE.containsMatchIn(it) && (it.length > 1 || KANJI.containsMatchIn(it)) }
            .distinct()
            .take(3)

    /** Possible dictionary forms of the word covering [index], best (longest) first. */
    fun wordAt(text: String, index: Int): WordAtPosition {
        val tokens = tokenizer.tokenize(text)
        var hovered = tokens.indexOfLast { it.position <= index }
        if (hovered < 0 || !JAPANESE.containsMatchIn(tokens[hovered].surface)) {
            return WordAtPosition(emptyList(), null)
        }
        // On an ending such as ました, look up the verb it belongs to.
        while (hovered > 0 && tokens[hovered].isEnding() && tokens[hovered - 1].canTakeEnding()) hovered--

        val candidates = mutableListOf<LookupCandidate>()
        for (first in maxOf(0, hovered - MAX_SPAN + 1)..hovered) {
            for (last in hovered..minOf(tokens.lastIndex, first + MAX_SPAN - 1)) {
                val stem = tokens.subList(first, last).joinToString("") { it.surface }
                for (text in listOf(stem + tokens[last].dictionaryForm(), stem + tokens[last].surface)) {
                    if (first < hovered && !KANJI.containsMatchIn(text)) continue
                    // Joined kana can sound like an unrelated word: は + いる is not 入る.
                    candidates += LookupCandidate(text, writtenOnly = first != last)
                }
            }
        }

        val token = tokens[hovered]
        val reading = token.reading?.takeIf { it != "*" && token.surface == token.dictionaryForm() }
        return WordAtPosition(
            candidates.distinctBy { it.text }.sortedByDescending { it.text.length },
            reading?.map { if (it in 'ァ'..'ヶ') it - 0x60 else it }?.joinToString("")
        )
    }

    private fun Token.dictionaryForm() = baseForm?.takeIf { it != "*" } ?: surface

    private fun Token.isEnding() =
        partOfSpeechLevel1 == "助動詞" ||
            (partOfSpeechLevel1 == "動詞" && partOfSpeechLevel2 in DEPENDENT) ||
            (partOfSpeechLevel1 == "助詞" && partOfSpeechLevel2 == "接続助詞" && surface in TE_FORMS)

    private fun Token.canTakeEnding() = partOfSpeechLevel1 in setOf("動詞", "形容詞") || isEnding()

    private companion object {
        val JAPANESE = Regex("[\u3040-\u309F\u30A0-\u30FA\u30FC-\u30FF\u3005\u4E00-\u9FFF]")
        val KANJI = Regex("[\u4E00-\u9FFF]")
        val CONTENT_WORDS = setOf("名詞", "動詞", "形容詞", "副詞", "感動詞", "連体詞", "接続詞")
        val DEPENDENT = setOf("非自立", "接尾")
        val TE_FORMS = setOf("て", "で", "ば", "ちゃ", "じゃ")
        const val MAX_SPAN = 5
    }
}
