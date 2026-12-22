package app.flux.sync

import androidx.sqlite.db.SupportSQLiteDatabase
import app.flux.data.db.MIGRATION_1_2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy

/**
 * Room refuses to open the database (the app crashes) if a migration creates tables that differ
 * from the entities. Compares MIGRATION_1_2 with the schema Room generated at build time.
 */
class MigrationTest {
    @Test fun migrationMatchesRoomSchema() {
        val run = ArrayList<String>()
        val db = Proxy.newProxyInstance(
            javaClass.classLoader, arrayOf(SupportSQLiteDatabase::class.java),
        ) { _, method, args ->
            if (method.name == "execSQL") run += args[0] as String
            null
        } as SupportSQLiteDatabase
        MIGRATION_1_2.migrate(db)

        val schema = File("schemas/app.flux.data.db.FluxDatabase/2.json")
        assertTrue("schema not generated at ${schema.absolutePath}", schema.exists())
        val expected = Regex("\"tableName\": \"([^\"]+)\",\\s*\"createSql\": \"([^\"]+)\"")
            .findAll(schema.readText())
            .associate { it.groupValues[1] to it.groupValues[2].replace("\${TABLE_NAME}", it.groupValues[1]) }
        assertEquals(7, expected.size)
        val old = setOf("usage", "apps", "wifi_networks", "speed_tests")
        assertEquals(expected.filterKeys { it !in old }.values.toSet(), run.toSet())
    }
}
