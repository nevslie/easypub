package io.github.nevslie.easypub.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy
import java.sql.Connection
import java.sql.DriverManager

/**
 * Führt Migration und Fortschritts-Abfrage gegen eine echte SQLite-Datenbank aus, ohne Emulator.
 * Ausgangspunkt und Ziel sind die von Room exportierten Schemas unter `app/schemas`.
 */
class MigrationTest {

    private lateinit var connection: Connection

    @Before
    fun setUp() {
        connection = DriverManager.getConnection("jdbc:sqlite::memory:")
        execute("PRAGMA foreign_keys = ON")
    }

    @After
    fun tearDown() = connection.close()

    @Test
    fun `migration 1 to 2 results in the exported schema`() {
        createSchema(1)
        migrate()
        val migrated = describeSchema()

        connection.close()
        setUp()
        createSchema(2)
        assertEquals(describeSchema(), migrated)
    }

    @Test
    fun `migration 2 to 3 results in the exported schema`() {
        createSchema(2)
        migrate(AppDatabase.MIGRATION_2_3)
        val migrated = describeSchema()

        connection.close()
        setUp()
        createSchema(3)
        assertEquals(describeSchema(), migrated)
    }

    @Test
    fun `migration 2 to 3 keeps books outside the trash`() {
        createSchema(1)
        insertBooks()
        migrate()
        val before = rows("SELECT * FROM books ORDER BY id")
        migrate(AppDatabase.MIGRATION_2_3)

        val columns = before.first().keys.joinToString()
        assertEquals(before, rows("SELECT $columns FROM books ORDER BY id"))
        assertEquals(2, rows("SELECT id FROM books WHERE trashedAt IS NULL AND trashedFrom IS NULL").size)
    }

    @Test
    fun `migration 1 to 2 keeps books and starts at the current position`() {
        createSchema(1)
        insertBooks()
        val before = rows("SELECT * FROM books ORDER BY id")
        migrate()

        val columns = before.first().keys.joinToString()
        assertEquals(before, rows("SELECT $columns FROM books ORDER BY id"))
        assertEquals(listOf(0.42, null), furthest())
    }

    @Test
    fun `furthest position only moves forward`() {
        createSchema(1)
        insertBooks()
        migrate()

        updateProgress(id = 1, progression = 0.6, candidate = 0.6)
        assertEquals(listOf(0.6, null), furthest())

        updateProgress(id = 1, progression = 0.2, candidate = 0.2)
        assertEquals(listOf(0.6, null), furthest())

        updateProgress(id = 1, progression = null, candidate = null)
        assertEquals(listOf(0.6, null), furthest())

        updateProgress(id = 1, progression = 0.9, candidate = null)
        assertEquals(listOf(0.6, null), furthest())
        // Die aktuelle Stelle folgt trotzdem jeder Meldung.
        assertEquals(0.9, rows("SELECT progression FROM books WHERE id = 1").single()["progression"])

        updateProgress(id = 2, progression = null, candidate = null)
        assertEquals(listOf(0.6, null), furthest())
        updateProgress(id = 2, progression = 0.1, candidate = 0.1)
        assertEquals(listOf(0.6, 0.1), furthest())
    }

    private fun insertBooks() {
        execute("INSERT INTO libraries (id, name, treeUri, addedAt) VALUES (1, 'Lib', 'content://lib', 1)")
        execute(
            """
            INSERT INTO books (id, libraryId, documentUri, relativePath, title, fileSize, lastModified,
                locatorJson, progression, lastOpenedAt, addedAt)
            VALUES (1, 1, 'content://a', 'a.epub', 'A', 10, 20, '{"href":"a"}', 0.42, 30, 40),
                   (2, 1, 'content://b', 'b.epub', 'B', 10, 20, NULL, NULL, NULL, 40)
            """
        )
    }

    private fun updateProgress(id: Long, progression: Double?, candidate: Double?) {
        val values = mapOf(
            ":id" to id,
            ":locatorJson" to "{}",
            ":progression" to progression,
            ":furthestCandidate" to candidate,
            ":openedAt" to 50L,
        )
        // Wie Room: jeder benannte Parameter wird zu einem eigenen Platzhalter.
        val names = Regex(":[a-zA-Z]+")
        connection.prepareStatement(BookDao.UPDATE_PROGRESS.replace(names, "?")).use { statement ->
            names.findAll(BookDao.UPDATE_PROGRESS).forEachIndexed { index, match ->
                statement.setObject(index + 1, values.getValue(match.value))
            }
            assertEquals(1, statement.executeUpdate())
        }
    }

    private fun furthest(): List<Any?> =
        rows("SELECT furthestProgression FROM books ORDER BY id").map { it["furthestProgression"] }

    /** Die Migration nutzt nur `execSQL`, alles andere darf hier fehlschlagen. */
    private fun migrate(migration: Migration = AppDatabase.MIGRATION_1_2) {
        val db = Proxy.newProxyInstance(
            javaClass.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java),
        ) { _, method, args ->
            check(method.name == "execSQL" && args.size == 1) { "Nicht unterstützt: ${method.name}" }
            execute(args[0] as String)
        } as SupportSQLiteDatabase
        migration.migrate(db)
    }

    private fun createSchema(version: Int) {
        val file = File("schemas/${AppDatabase::class.java.name}/$version.json")
        val entities = JSONObject(file.readText()).getJSONObject("database").getJSONArray("entities")
        for (entity in entities.objects()) {
            val table = entity.getString("tableName")
            val indices = entity.optJSONArray("indices")?.objects().orEmpty()
            (listOf(entity) + indices).forEach {
                execute(it.getString("createSql").replace("\${TABLE_NAME}", table))
            }
        }
    }

    /**
     * Das, was Room beim Start vergleicht: Spalten samt Typ, NOT NULL und Standardwert,
     * Fremdschlüssel und Indizes. Die Reihenfolge der Spalten spielt dabei keine Rolle.
     */
    private fun describeSchema(): Map<String, Any> =
        rows("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'")
            .map { it["name"] as String }
            .associateWith { table ->
                listOf(
                    rows("PRAGMA table_info(`$table`)").map { it - "cid" }.toSet(),
                    rows("PRAGMA foreign_key_list(`$table`)").toSet(),
                    rows("PRAGMA index_list(`$table`)").map { index ->
                        (index - "seq") to rows("PRAGMA index_info(`${index["name"]}`)").map { it["name"] }
                    }.toSet(),
                )
            }

    private fun JSONArray.objects(): List<JSONObject> = List(length(), ::getJSONObject)

    private fun execute(sql: String) {
        connection.createStatement().use { it.execute(sql) }
    }

    private fun rows(sql: String): List<Map<String, Any?>> =
        connection.createStatement().use { statement ->
            val result = statement.executeQuery(sql)
            val columns = (1..result.metaData.columnCount).map(result.metaData::getColumnName)
            buildList {
                while (result.next()) add(columns.associateWith { result.getObject(it) })
            }
        }
}
