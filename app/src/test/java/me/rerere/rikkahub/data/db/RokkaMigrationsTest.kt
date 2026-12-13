package me.rerere.rikkahub.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.rerere.ai.ui.UIMessage
import me.rerere.rikkahub.utils.JsonInstant
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * Rokka: upgrades a database of every schema a user of the fork can have, the way the app does, so a
 * merge that breaks the chain fails `./gradlew test` instead of the user's app.
 *
 * The starting points are the exported schemas from the version below the fork's first schema change
 * on; every version since has shipped in a fork release, so the list needs no upkeep. Each database
 * is created as its release left it, seeded, and opened through Room with the steps the app
 * registers. Room then finds a path, runs it, checks the result against the entities and stamps the
 * identity hash of the current schema, which the last assertion reads. See CUSTOMIZATIONS.md,
 * "Database changes".
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class RokkaMigrationsTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun `every schema a user can have is upgraded to the current one`() {
        // 33 is the version below the fork's first schema change, so the step into it is covered as well
        (33 until currentVersion()).forEach(::assertUpgraded)
    }

    private fun assertUpgraded(from: Int) {
        val name = "upgrade-from-$from.db"
        val before = schema(from)
        createDatabase(name, before).use { db ->
            // Upstream's test data for its preview migration: "normal" ends in a node with two
            // branches and the second one selected, "broken" in an unreadable node, "empty" has none.
            listOf("normal", "broken", "empty").forEach { id ->
                db.insertRow(before, "ConversationEntity", "id" to id)
            }
            fun node(conversationId: String, index: Int, messages: String, selectIndex: Int = 0) = db.insertRow(
                before,
                "message_node",
                "id" to "$conversationId-$index",
                "conversation_id" to conversationId,
                "node_index" to index,
                "messages" to messages,
                "select_index" to selectIndex,
            )
            node("normal", 0, messages(UIMessage.user("你好")))
            node("normal", 1, messages(UIMessage.assistant("旧回复"), UIMessage.assistant("**新**回复")), selectIndex = 1)
            node("broken", 0, messages(UIMessage.user("还能读到的消息")))
            node("broken", 1, "[{not json")
            // The fork's own column, with a value that has to survive
            db.insertRow(
                before,
                "workspaces",
                "id" to "ws",
                "shell_command_whitelist" to
                    if (hasColumn(before, "workspaces", "shell_command_whitelist")) """["git status"]""" else null,
            )
        }

        val db = AppDatabaseFactory.builder(context, name).build()
        val open = db.openHelper.writableDatabase // the upgrade and Room's check of the result happen here
        try {
            // The preview is backfilled by upstream's migration; where the column already exists it keeps its default
            val previews = if (hasColumn(before, "ConversationEntity", "preview")) {
                mapOf("normal" to "", "broken" to "", "empty" to "")
            } else {
                mapOf("normal" to "新回复", "broken" to "还能读到的消息", "empty" to "")
            }
            assertEquals("from $from: previews", previews, open.rows("SELECT id, preview FROM ConversationEntity"))

            val whitelist = if (hasColumn(
                    before,
                    "workspaces",
                    "shell_command_whitelist"
                )) {
                """["git status"]"""
            } else {
                "[]"
            }
            assertEquals(
                "from $from: whitelist",
                whitelist,
                open.value("SELECT shell_command_whitelist FROM workspaces WHERE id = 'ws'")
            )

            val current = schema(currentVersion())
            assertEquals("from $from: version", current["version"]!!.jsonPrimitive.content.toInt(), open.version)
            assertEquals(
                "from $from: identity hash",
                current["identityHash"]!!.jsonPrimitive.content,
                open.value("SELECT identity_hash FROM room_master_table")
            )
        } finally {
            db.close()
        }
    }

    /** A database with the schema [schema] describes, i.e. what the release of that version left on disk. */
    private fun createDatabase(name: String, schema: JsonObject): SQLiteDatabase {
        val entities = schema["entities"]!!.jsonArray.map { it.jsonObject }
        return context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).apply {
            entities.forEach { entity ->
                val statements =
                    listOf(entity["createSql"]!!) +
                        entity["indices"]?.jsonArray.orEmpty().map { it.jsonObject["createSql"]!! }
                statements.forEach {
                    execSQL(
                        it.jsonPrimitive.content.replace("\${TABLE_NAME}", entity["tableName"]!!.jsonPrimitive.content)
                    )
                }
            }
            schema["setupQueries"]!!.jsonArray.forEach { execSQL(it.jsonPrimitive.content) }
            version = schema["version"]!!.jsonPrimitive.content.toInt()
        }
    }

    /** Adds a row, giving every required column that [values] leaves out a value of its type. */
    private fun SQLiteDatabase.insertRow(schema: JsonObject, table: String, vararg values: Pair<String, Any?>) {
        val fields = schema["entities"]!!.jsonArray.map { it.jsonObject }.first {
            it["tableName"]!!.jsonPrimitive.content ==
                table
        }["fields"]!!
            .jsonArray.map { it.jsonObject }
        val given = values.filter { it.second != null }.toMap()
        // The schema file leaves both keys out rather than writing false or null
        val required = fields.filter {
            it["notNull"]?.jsonPrimitive?.booleanOrNull == true &&
                it["defaultValue"]?.jsonPrimitive?.contentOrNull == null
        }
        val columns = (required.map { it["columnName"]!!.jsonPrimitive.content } + given.keys).distinct()
        val args: List<Any?> = columns.map { column ->
            given[column]
                ?: when (fields.first {
                    it["columnName"]!!.jsonPrimitive.content == column
                }["affinity"]!!.jsonPrimitive.content) {
                    "INTEGER", "NUMERIC" -> 0
                    "REAL" -> 0.0
                    "BLOB" -> ByteArray(0)
                    else -> ""
                }
        }
        execSQL(
            "INSERT INTO $table (${columns.joinToString()}) VALUES (${columns.joinToString(",") { "?" }})",
            args.toTypedArray()
        )
    }

    private fun messages(vararg messages: UIMessage) = JsonInstant.encodeToString(messages.toList())

    private fun hasColumn(schema: JsonObject, table: String, column: String) =
        schema["entities"]!!.jsonArray.map {
            it.jsonObject
        }.first { it["tableName"]!!.jsonPrimitive.content == table }["fields"]!!
            .jsonArray.any { it.jsonObject["columnName"]!!.jsonPrimitive.content == column }

    private fun SupportSQLiteDatabase.rows(query: String): Map<String, String> =
        query(
            query
        ).use { cursor -> buildMap { while (cursor.moveToNext()) put(cursor.getString(0), cursor.getString(1)) } }

    private fun SupportSQLiteDatabase.value(query: String): String = query(query).use { cursor ->
        cursor.moveToFirst()
        cursor.getString(0)
    }

    private fun schema(version: Int) =
        Json.parseToJsonElement(File(schemasDir, "$version.json").readText()).jsonObject["database"]!!.jsonObject

    /** The version KSP last exported, i.e. the one `AppDatabase` declares. */
    private fun currentVersion() = schemasDir.listFiles()!!.filter {
        it.extension == "json"
    }.maxOf { it.nameWithoutExtension.toInt() }

    // The unit tests run in the module directory
    private val schemasDir =
        File("schemas/${AppDatabase::class.java.name}").takeIf { it.isDirectory }
            ?: File("app/schemas/${AppDatabase::class.java.name}")
}
