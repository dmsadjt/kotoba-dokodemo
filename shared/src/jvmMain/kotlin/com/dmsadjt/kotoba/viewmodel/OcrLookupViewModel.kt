package com.dmsadjt.kotoba.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dmsadjt.kotoba.DictionaryDataSource
import com.dmsadjt.kotoba.DictionaryEntry
import com.dmsadjt.kotoba.Memo
import com.dmsadjt.kotoba.MemoRepository
import com.dmsadjt.kotoba.ocr.JapaneseNormalizer
import java.awt.Point

/** [cursor] is where the popup opens; null means the middle of the screen. */
class LookupPopup(
    val entries: List<DictionaryEntry>,
    val message: String? = null,
    val cursor: Point? = null
)

class OcrLookupViewModel(
    private val dictionaryDataSource: DictionaryDataSource,
    private val japaneseNormalizer: JapaneseNormalizer,
    private val memoRepository: MemoRepository
) {
    var popup by mutableStateOf<LookupPopup?>(null)
        private set

    /** Clipboard text: the first few words of it. */
    fun processOcrText(raw: String) {
        val entries = japaneseNormalizer.extractLookupCandidates(raw)
            .flatMap { dictionaryDataSource.find(it).take(MAX_PER_WORD) }
            .distinctBy { it.id }
        popup = if (entries.isEmpty()) null else LookupPopup(entries)
    }

    /** Text on screen: the word covering [index]. */
    fun showWordAt(text: String, index: Int, cursor: Point) {
        val entries = findWordAt(text, index)
        popup = if (entries.isEmpty()) {
            LookupPopup(emptyList(), "No entry found in: $text", cursor)
        } else {
            LookupPopup(entries, cursor = cursor)
        }
    }

    internal fun findWordAt(text: String, index: Int): List<DictionaryEntry> {
        val word = japaneseNormalizer.wordAt(text, index)
        return word.candidates
            .flatMap { candidate ->
                dictionaryDataSource.find(candidate.text)
                    .filter { !candidate.writtenOnly || it.word == candidate.text }
                    .sortedByDescending { it.reading == word.reading }
            }
            .distinctBy { it.id }
            .take(MAX_ENTRIES)
    }

    fun showMessage(message: String, cursor: Point?) {
        popup = LookupPopup(emptyList(), message, cursor)
    }

    fun saveMemo(entry: DictionaryEntry) {
        memoRepository.insert(
            Memo(
                word = entry.word,
                reading = entry.reading,
                meaning = entry.meaning
            )
        )
    }

    fun clearResults() {
        popup = null
    }

    private companion object {
        const val MAX_PER_WORD = 3
        const val MAX_ENTRIES = 6
    }
}
