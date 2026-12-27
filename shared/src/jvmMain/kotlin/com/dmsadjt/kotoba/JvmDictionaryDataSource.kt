package com.dmsadjt.kotoba

import java.io.File
import java.sql.Connection
import java.sql.DriverManager

class JvmDictionaryDataSource(
    private val dbFile: File = File(System.getProperty("user.home"), ".kotoba/jmdict.db")
) : DictionaryDataSource, AutoCloseable {
    // One connection for the app's lifetime; access is guarded by @Synchronized.
    private var connection: Connection? = null

    private fun open(): Connection = connection ?: run {
        if (!dbFile.exists()) copyBundledDictionary()
        DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").also { conn ->
            conn.createStatement().use { st -> CREATE_INDEXES_SQL.forEach(st::executeUpdate) }
            connection = conn
        }
    }

    private fun copyBundledDictionary() {
        dbFile.absoluteFile.parentFile.mkdirs()
        val loader = Thread.currentThread().contextClassLoader ?: javaClass.classLoader
        val resource = checkNotNull(loader.getResourceAsStream("files/jmdict.db")) { "Bundled dictionary missing" }
        resource.use { input -> dbFile.outputStream().use { input.copyTo(it) } }
    }

    @Synchronized
    override fun find(word: String): List<DictionaryEntry> =
        open().prepareStatement(FIND_ENTRIES_SQL).use { stmt ->
            for (i in 1..3) stmt.setString(i, word)
            stmt.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        add(DictionaryEntry(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4)))
                    }
                }
            }
        }

    @Synchronized
    override fun close() {
        connection?.close()
        connection = null
    }
}
