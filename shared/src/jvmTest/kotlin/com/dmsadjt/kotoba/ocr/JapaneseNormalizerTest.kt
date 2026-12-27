package com.dmsadjt.kotoba.ocr

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JapaneseNormalizerTest {
    private val normalizer = JapaneseNormalizer()

    private fun candidates(text: String, hover: String) =
        normalizer.wordAt(text, text.indexOf(hover)).candidates.map { it.text }

    @Test
    fun clipboardKeepsKanaWords() {
        assertEquals(listOf("ありがとう"), normalizer.extractLookupCandidates("ありがとう"))
        assertTrue("すごい" in normalizer.extractLookupCandidates("すごい映画"))
    }

    @Test
    fun conjugatedVerbGivesDictionaryForm() = assertTrue("食べる" in candidates("魚を食べました", "食"))

    @Test
    fun endingBelongsToItsVerb() = assertTrue("食べる" in candidates("魚を食べました", "した"))

    @Test
    fun joinedKanaMustMatchTheWrittenForm() =
        assertTrue(normalizer.wordAt("猫はいる", 1).candidates.first { it.text == "はいる" }.writtenOnly)

    @Test
    fun punctuationHasNoWord() = assertEquals(emptyList(), candidates("はい。", "。"))

    @Test
    fun readingComesFromTheSentence() = assertEquals("なま", normalizer.wordAt("生の魚", 0).reading)
}
