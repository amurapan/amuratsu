package org.skepsun.kototoro.backups.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.skepsun.kototoro.reader.novel.annotation.NovelMarkingEntity

@Serializable
internal data class NovelMarkingBackup(
    @SerialName("manga_id") val mangaId: Long,
    @SerialName("chapter_id") val chapterId: Long,
    @SerialName("chapter_index") val chapterIndex: Int,
    @SerialName("start_offset") val startOffset: Int,
    @SerialName("end_offset") val endOffset: Int,
    @SerialName("selected_text") val selectedText: String,
    @SerialName("note") val note: String? = null,
    @SerialName("created_at") val createdAt: Long,
    @SerialName("updated_at") val updatedAt: Long,
    @SerialName("color") val color: Int = 0,
    @SerialName("style") val style: Int = 0,
) {

    constructor(entity: NovelMarkingEntity) : this(
        entity.mangaId, entity.chapterId, entity.chapterIndex, entity.startOffset, entity.endOffset,
        entity.selectedText, entity.note, entity.createdAt, entity.updatedAt, entity.color, entity.style,
    )

    fun toEntity() = NovelMarkingEntity(
        mangaId = mangaId, chapterId = chapterId, chapterIndex = chapterIndex, startOffset = startOffset,
        endOffset = endOffset, selectedText = selectedText, note = note, createdAt = createdAt,
        updatedAt = updatedAt, color = color, style = style,
    )
}
