package com.eva.assistant

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BrainMemory(
    val id: Long,
    val category: String,   // "followup", "commitment", "person", "fact"
    val entity: String,     // Person / Site / Topic name (optional)
    val content: String,
    val status: String,     // "open" or "done"
    val createdAt: Long
)

class EvaSecondBrainDb(ctx: Context) : SQLiteOpenHelper(ctx, "eva_second_brain.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS memories (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                category TEXT NOT NULL,
                entity TEXT NOT NULL DEFAULT '',
                content TEXT NOT NULL,
                status TEXT NOT NULL DEFAULT 'open',
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_mem_status ON memories(status)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_mem_entity ON memories(entity)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
}

object EvaSecondBrain {
    @Volatile
    private var dbHelper: EvaSecondBrainDb? = null

    private fun db(ctx: Context): EvaSecondBrainDb {
        return dbHelper ?: synchronized(this) {
            dbHelper ?: EvaSecondBrainDb(ctx.applicationContext).also { dbHelper = it }
        }
    }

    fun saveMemory(
        ctx: Context,
        content: String,
        category: String = "fact",
        entity: String = ""
    ): Long {
        val clean = content.trim()
        if (clean.isBlank()) return -1L
        val cv = ContentValues().apply {
            put("category", category.lowercase(Locale.US))
            put("entity", entity.trim())
            put("content", clean)
            put("status", "open")
            put("created_at", System.currentTimeMillis())
        }
        return db(ctx).writableDatabase.insert("memories", null, cv)
    }

    fun getPendingFollowUps(ctx: Context, limit: Int = 10): List<BrainMemory> {
        val list = mutableListOf<BrainMemory>()
        val cur = db(ctx).readableDatabase.rawQuery(
            "SELECT id, category, entity, content, status, created_at FROM memories " +
                "WHERE status = 'open' AND category IN ('followup', 'commitment') " +
                "ORDER BY created_at DESC LIMIT ?",
            arrayOf(limit.toString())
        )
        cur.use {
            while (it.moveToNext()) {
                list.add(
                    BrainMemory(
                        id = it.getLong(0),
                        category = it.getString(1),
                        entity = it.getString(2),
                        content = it.getString(3),
                        status = it.getString(4),
                        createdAt = it.getLong(5)
                    )
                )
            }
        }
        return list
    }

    fun search(ctx: Context, query: String, limit: Int = 8): List<BrainMemory> {
        val tokens = query.lowercase(Locale.US)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 }
            .distinct()
            .take(5)

        val list = mutableListOf<BrainMemory>()
        val rdb = db(ctx).readableDatabase

        if (tokens.isEmpty()) {
            val cur = rdb.rawQuery(
                "SELECT id, category, entity, content, status, created_at FROM memories ORDER BY created_at DESC LIMIT ?",
                arrayOf(limit.toString())
            )
            cur.use {
                while (it.moveToNext()) {
                    list.add(BrainMemory(it.getLong(0), it.getString(1), it.getString(2), it.getString(3), it.getString(4), it.getLong(5)))
                }
            }
            return list
        }

        val where = tokens.joinToString(" OR ") { "(LOWER(content) LIKE ? OR LOWER(entity) LIKE ? OR LOWER(category) LIKE ?)" }
        val args = mutableListOf<String>()
        for (t in tokens) {
            val pat = "%$t%"
            args.add(pat); args.add(pat); args.add(pat)
        }
        args.add(limit.toString())

        val cur = rdb.rawQuery(
            "SELECT id, category, entity, content, status, created_at FROM memories WHERE $where ORDER BY created_at DESC LIMIT ?",
            args.toTypedArray()
        )
        cur.use {
            while (it.moveToNext()) {
                list.add(BrainMemory(it.getLong(0), it.getString(1), it.getString(2), it.getString(3), it.getString(4), it.getLong(5)))
            }
        }
        return list
    }

    fun markDoneByKeyword(ctx: Context, query: String): Int {
        val matches = search(ctx, query, 3).filter { it.status == "open" }
        if (matches.isEmpty()) return 0
        val target = matches.first()
        val cv = ContentValues().apply { put("status", "done") }
        return db(ctx).writableDatabase.update("memories", cv, "id = ?", arrayOf(target.id.toString()))
    }

    fun buildContextForPrompt(ctx: Context, userQuery: String): String {
        val rel = search(ctx, userQuery, 5)
        if (rel.isEmpty()) return ""
        val fmt = SimpleDateFormat("dd MMM", Locale.US)
        val lines = rel.joinToString("\n") { m ->
            val dt = fmt.format(Date(m.createdAt))
            val tag = if (m.entity.isNotBlank()) "[${m.category}/${m.entity}/$dt/${m.status}]" else "[${m.category}/$dt/${m.status}]"
            "- $tag ${m.content}"
        }
        return "Relevant Personal Memory:\n$lines\n"
    }

    fun exportJson(ctx: Context): String {
        val arr = JSONArray()
        val cur = db(ctx).readableDatabase.rawQuery(
            "SELECT id, category, entity, content, status, created_at FROM memories ORDER BY created_at DESC",
            null
        )
        cur.use {
            while (it.moveToNext()) {
                arr.put(JSONObject().apply {
                    put("id", it.getLong(0))
                    put("category", it.getString(1))
                    put("entity", it.getString(2))
                    put("content", it.getString(3))
                    put("status", it.getString(4))
                    put("createdAt", it.getLong(5))
                })
            }
        }
        return arr.toString(2)
    }
}
