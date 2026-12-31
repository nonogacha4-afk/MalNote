package com.malnote.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class MalNoteDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_NOTES (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                created_at_ms INTEGER NOT NULL,
                duration_ms INTEGER NOT NULL,
                time_of_day TEXT NOT NULL,
                place_label TEXT NOT NULL,
                latitude REAL,
                longitude REAL,
                audio_path TEXT NOT NULL,
                transcript_text TEXT NOT NULL,
                source TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_notes_created_at ON $TABLE_NOTES(created_at_ms DESC)")
        db.execSQL("CREATE INDEX idx_notes_time_of_day ON $TABLE_NOTES(time_of_day)")
        db.execSQL("CREATE INDEX idx_notes_place_label ON $TABLE_NOTES(place_label)")

        db.execSQL(
            """
            CREATE TABLE $TABLE_SEGMENTS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                note_id INTEGER NOT NULL,
                start_ms INTEGER NOT NULL,
                end_ms INTEGER NOT NULL,
                text TEXT NOT NULL,
                FOREIGN KEY(note_id) REFERENCES $TABLE_NOTES(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_segments_note_id ON $TABLE_SEGMENTS(note_id, start_ms ASC)")

        db.execSQL(
            """
            CREATE TABLE $TABLE_PLACE_ALIASES (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                label TEXT NOT NULL UNIQUE,
                latitude REAL NOT NULL,
                longitude REAL NOT NULL,
                radius_meters REAL NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    companion object {
        const val DB_NAME = "malnote.db"
        const val DB_VERSION = 1

        const val TABLE_NOTES = "voice_notes"
        const val TABLE_SEGMENTS = "transcript_segments"
        const val TABLE_PLACE_ALIASES = "place_aliases"
    }
}
