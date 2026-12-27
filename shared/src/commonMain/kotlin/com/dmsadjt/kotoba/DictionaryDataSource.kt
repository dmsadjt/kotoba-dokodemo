package com.dmsadjt.kotoba

interface DictionaryDataSource {
    /** Entries written as [word], then entries only read as [word] (so kana finds kanji words). */
    fun find(word: String): List<DictionaryEntry>

    fun lookup(word: String): DictionaryEntry? = find(word).firstOrNull()
}

internal const val FIND_ENTRIES_SQL =
    "SELECT id, word, reading, meaning, 0 AS rank FROM dictionary WHERE word = ? " +
        "UNION ALL " +
        "SELECT id, word, reading, meaning, 1 AS rank FROM dictionary WHERE reading = ? AND word <> ? " +
        "ORDER BY rank, id"

/** The bundled dictionary has no indexes, so they are added once to the copy on the device. */
internal val CREATE_INDEXES_SQL = listOf(
    "CREATE INDEX IF NOT EXISTS idx_dictionary_word ON dictionary(word)",
    "CREATE INDEX IF NOT EXISTS idx_dictionary_reading ON dictionary(reading)"
)
