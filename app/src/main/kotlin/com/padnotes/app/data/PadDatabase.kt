package com.padnotes.app.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction

@Entity(tableName = "page")
class PageEntity(
    @PrimaryKey val id: String,
    val width: Float,
    val height: Float,
    val createdAt: Long,
    val updatedAt: Long,
)

/** One finished stroke. [points] holds the pen input, encoded as [formatVersion] says. */
@Entity(
    tableName = "stroke",
    foreignKeys = [ForeignKey(PageEntity::class, ["id"], ["pageId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("pageId", "zOrder")],
)
class StrokeEntity(
    @PrimaryKey val id: String,
    val pageId: String,
    val zOrder: Long,
    val brushFamily: String,
    val colorArgb: Int,
    val size: Float,
    val epsilon: Float,
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB) val points: ByteArray,
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float,
    val formatVersion: Int,
    val createdAt: Long,
)

@Dao
interface PageDao {
    @Query("SELECT * FROM page ORDER BY createdAt LIMIT 1")
    suspend fun firstPage(): PageEntity?

    @Insert
    suspend fun insertPage(page: PageEntity)

    @Query("SELECT id FROM stroke WHERE pageId = :pageId ORDER BY zOrder")
    suspend fun strokeIds(pageId: String): List<String>

    /** In parts, because Android reads query results through a window of about 2 MB. */
    @Query("SELECT * FROM stroke WHERE id IN (:ids) ORDER BY zOrder")
    suspend fun strokes(ids: List<String>): List<StrokeEntity>

    /** Replacing makes a repeated write harmless; a conflict here would block all later saving. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStrokes(strokes: List<StrokeEntity>)

    @Query("DELETE FROM stroke WHERE id = :id")
    suspend fun deleteStroke(id: String)

    @Query("UPDATE page SET updatedAt = :time WHERE id = :pageId")
    suspend fun touchPage(pageId: String, time: Long)

    /** All or nothing, so that a crash can never leave half an action behind. */
    @Transaction
    suspend fun change(pageId: String, removed: List<String>, added: List<StrokeEntity>, time: Long) {
        removed.forEach { deleteStroke(it) }
        insertStrokes(added)
        touchPage(pageId, time)
    }
}

/** Every change of the tables needs a new version and a tested migration. Never a destructive one. */
@Database(entities = [PageEntity::class, StrokeEntity::class], version = 1)
abstract class PadDatabase : RoomDatabase() {
    abstract fun pages(): PageDao

    companion object {
        const val FILE = "padnotes.db"
    }
}
