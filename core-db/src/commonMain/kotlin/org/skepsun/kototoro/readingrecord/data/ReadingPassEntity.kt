package org.skepsun.kototoro.readingrecord.data

import androidx.room.Entity
import androidx.room.ForeignKey
import org.skepsun.kototoro.core.db.entity.MangaEntity

@Entity(tableName = "reading_passes", primaryKeys = ["work", "nextStart"], foreignKeys = [
    ForeignKey(entity = MangaEntity::class, parentColumns = ["manga_id"], childColumns = ["work"], onDelete = ForeignKey.CASCADE),
])
data class ReadingPassEntity(
    val work: Long,
    val started: Long,
    val lastActivity: Long,
    val finished: Boolean,
    val nextStart: Long,
    val chapter: Long,
    val page: Int,
    val scroll: Float,
    val progress: Float,
    val rating: Float?,
)
