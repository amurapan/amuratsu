package org.skepsun.kototoro.core.db.migrations

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

open class Migration89To90 : Migration(89, 90) {
    override fun migrate(connection: SQLiteConnection) = connection.execSQL(SQL)

    companion object {
        const val SQL = "CREATE TABLE IF NOT EXISTS reading_passes (work INTEGER NOT NULL, started INTEGER NOT NULL, " +
            "lastActivity INTEGER NOT NULL, finished INTEGER NOT NULL, nextStart INTEGER NOT NULL, chapter INTEGER NOT NULL, " +
            "page INTEGER NOT NULL, scroll REAL NOT NULL, progress REAL NOT NULL, rating REAL, PRIMARY KEY(work, nextStart), " +
            "FOREIGN KEY(work) REFERENCES manga(manga_id) ON UPDATE NO ACTION ON DELETE CASCADE)"
    }
}
