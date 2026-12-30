package textbooks.debugs.li.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface BookDao {
    @Upsert
    suspend fun upsertBook(book: BookEntity)

    @Query("SELECT * FROM book WHERE id = :id")
    suspend fun getBook(id: String): BookEntity?

    @Query(
        "UPDATE book SET crawledChapters=:crawled, failedChapters=:failed, updatedAt=:updatedAt " +
            "WHERE id=:id"
    )
    suspend fun updateCounts(id: String, crawled: Int, failed: Int, updatedAt: Long)
}

@Dao
interface ChapterDao {
    @Upsert
    suspend fun upsertChapter(chapter: ChapterEntity)

    @Query("SELECT * FROM chapter WHERE bookId=:bookId ORDER BY `index` ASC")
    suspend fun listByBook(bookId: String): List<ChapterEntity>

    @Query("SELECT * FROM chapter WHERE chapterId=:chapterId")
    suspend fun getChapter(chapterId: String): ChapterEntity?

    @Query("SELECT COUNT(*) FROM chapter WHERE bookId=:bookId AND state=:state")
    suspend fun countByState(bookId: String, state: Int): Int
}

@Dao
interface ContentDao {
    @Upsert
    suspend fun upsertContent(content: ChapterContentEntity)

    @Query("SELECT * FROM chapter_content WHERE chapterId=:chapterId")
    suspend fun getContent(chapterId: String): ChapterContentEntity?
}
