package com.dmsadjt.kotoba

import android.content.Context
import android.database.sqlite.SQLiteDatabase

class AndroidDictionaryDataSource(context: Context) : DictionaryDataSource {
    private val db: SQLiteDatabase by lazy {
        val dbFile = context.getDatabasePath("jmdict.db")
        if (!dbFile.exists()) {
            dbFile.parentFile?.mkdirs()
            context.assets.open("jmdict.db").use { input ->
                dbFile.outputStream().use { outputStream ->
                    input.copyTo(outputStream)
                }
            }
        }
        SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).also {
            CREATE_INDEXES_SQL.forEach(it::execSQL)
        }
    }

    override fun find(word: String): List<DictionaryEntry> =
        db.rawQuery(FIND_ENTRIES_SQL, arrayOf(word, word, word)).use {
            buildList {
                while (it.moveToNext()) {
                    add(DictionaryEntry(it.getLong(0), it.getString(1), it.getString(2), it.getString(3)))
                }
            }
        }
}
