package com.malnote.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Lightweight standalone SQLite store for AI-generated meeting summaries (`malnote_summaries.db`),
 * keeping Blood `bsqlite` (`malnote.db`) untouched.
 */
class NoteSummaryStore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS note_summaries (
                note_id INTEGER PRIMARY KEY,
                summary_text TEXT NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
    }

    fun getSummary(noteId: Long): String? = runCatching {
        readableDatabase.rawQuery(
            "SELECT summary_text FROM note_summaries WHERE note_id = ?",
            arrayOf(noteId.toString())
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    fun saveSummary(noteId: Long, summaryText: String) {
        runCatching {
            val cv = ContentValues().apply {
                put("note_id", noteId)
                put("summary_text", summaryText)
                put("updated_at", System.currentTimeMillis())
            }
            writableDatabase.insertWithOnConflict(
                "note_summaries",
                null,
                cv,
                SQLiteDatabase.CONFLICT_REPLACE
            )
        }
    }

    fun deleteSummary(noteId: Long) {
        runCatching {
            writableDatabase.delete("note_summaries", "note_id = ?", arrayOf(noteId.toString()))
        }
    }

    companion object {
        private const val DB_NAME = "malnote_summaries.db"
        private const val DB_VERSION = 1
    }
}
