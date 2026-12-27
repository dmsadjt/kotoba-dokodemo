package com.dmsadjt.kotoba

import java.io.File
import java.sql.DriverManager
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JvmDictionaryDataSourceTest {
    private val file = File.createTempFile("jmdict", ".db").also { f ->
        DriverManager.getConnection("jdbc:sqlite:$f").use { conn ->
            conn.createStatement().use {
                it.executeUpdate("CREATE TABLE dictionary (id INTEGER NOT NULL PRIMARY KEY, word TEXT NOT NULL, reading TEXT NOT NULL, meaning TEXT NOT NULL)")
                it.executeUpdate("INSERT INTO dictionary VALUES (1,'食べる','たべる','to eat'),(2,'歯','は','tooth'),(3,'は','は','topic marker')")
            }
        }
    }
    private val source = JvmDictionaryDataSource(file)

    @AfterTest
    fun cleanUp() {
        source.close()
        // On Windows this only succeeds if no connection was left open.
        assertTrue(file.delete())
    }

    @Test
    fun findsKanjiWordByItsKana() = assertEquals("食べる", source.lookup("たべる")?.word)

    @Test
    fun writtenMatchComesBeforeReadingMatch() = assertEquals(listOf("は", "歯"), source.find("は").map { it.word })

    @Test
    fun searchesUseIndexes() {
        source.find("は")
        DriverManager.getConnection("jdbc:sqlite:$file").use { conn ->
            conn.prepareStatement("EXPLAIN QUERY PLAN $FIND_ENTRIES_SQL").use { stmt ->
                stmt.executeQuery().use { rs ->
                    val plan = buildList { while (rs.next()) add(rs.getString("detail")) }
                    assertTrue(plan.none { it.startsWith("SCAN dictionary") }, plan.toString())
                }
            }
        }
    }
}
