package textbooks.debugs.li.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 书籍（目录）持久化实体。bookId 优先取 URL 中的书籍 ID，无法解析时回退为归一化 URL 哈希。
 */
@Entity(tableName = "book")
data class BookEntity(
    @PrimaryKey val id: String,
    val sourceUrl: String,
    val title: String?,
    val totalChapters: Int = 0,
    val crawledChapters: Int = 0,
    val failedChapters: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * 章节条目持久化实体。state 取值见 [textbooks.debugs.li.data.batch.ChapterStates]。
 */
@Entity(
    tableName = "chapter",
    indices = [
        Index(value = ["bookId"]),
        Index(value = ["bookId", "index"], unique = true)
    ]
)
data class ChapterEntity(
    @PrimaryKey val chapterId: String,
    val bookId: String,
    val index: Int,
    val title: String,
    val url: String,
    val state: Int = 0,
    val retryCount: Int = 0,
    val errorMsg: String? = null,
    val wordCount: Int = 0,
    val pageCount: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

/** 章节正文持久化实体；paragraphs 以空行（\n\n）拼接存储，导出时拆分还原。 */
@Entity(tableName = "chapter_content")
data class ChapterContentEntity(
    @PrimaryKey val chapterId: String,
    val title: String,
    val paragraphs: String,
    val wordCount: Int,
    val pageCount: Int,
    val sourceUrl: String,
    val fetchedAt: Long = System.currentTimeMillis()
)
