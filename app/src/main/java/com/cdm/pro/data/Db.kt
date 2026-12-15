package com.cdm.pro.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

enum class Status { QUEUED, RUNNING, PAUSED, COMPLETED, FAILED, CANCELLED }

/** File categories used for auto-categorize, the Files tab and stats. */
object Category {
    const val VIDEO = "video"
    const val MUSIC = "music"
    const val ARCHIVE = "archive"
    const val DOCUMENT = "document"
    const val IMAGE = "image"
    const val APP = "app"
    const val OTHER = "other"

    val all = listOf(VIDEO, MUSIC, ARCHIVE, DOCUMENT, IMAGE, APP, OTHER)

    fun label(key: String): String = when (key) {
        VIDEO -> "ویدیو"
        MUSIC -> "موسیقی"
        ARCHIVE -> "فشرده"
        DOCUMENT -> "سند"
        IMAGE -> "تصویر"
        APP -> "برنامه"
        else -> "سایر"
    }

    /** Sub-folder name inside Download/CDM for auto-categorized files. */
    fun folder(key: String): String = when (key) {
        VIDEO -> "ویدیو"
        MUSIC -> "موسیقی"
        ARCHIVE -> "فشرده"
        DOCUMENT -> "سند"
        IMAGE -> "تصویر"
        APP -> "برنامه"
        else -> "سایر"
    }

    fun of(fileName: String, mimeType: String?): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when {
            mimeType?.startsWith("video/") == true ||
                ext in setOf("mp4", "mkv", "avi", "mov", "webm", "3gp", "ts", "m4v", "wmv", "flv") -> VIDEO
            mimeType?.startsWith("audio/") == true ||
                ext in setOf("mp3", "aac", "flac", "ogg", "wav", "m4a", "opus", "wma") -> MUSIC
            mimeType?.startsWith("image/") == true ||
                ext in setOf("jpg", "jpeg", "png", "gif", "webp", "svg", "bmp", "heic") -> IMAGE
            ext in setOf("zip", "rar", "7z", "tar", "gz", "xz", "bz2", "iso") -> ARCHIVE
            ext == "apk" -> APP
            mimeType?.startsWith("text/") == true || mimeType == "application/pdf" ||
                ext in setOf("pdf", "txt", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "rtf", "epub", "srt") -> DOCUMENT
            else -> OTHER
        }
    }
}

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val fileName: String,
    val mimeType: String? = null,
    val totalBytes: Long = -1,
    val downloadedBytes: Long = 0,
    val status: String = Status.QUEUED.name,
    val parts: Int = 8,
    val supportsRange: Boolean = false,
    val tempPath: String = "",
    val finalPath: String? = null,
    val publicUri: String? = null,
    /** bytes per second, 0 = unlimited */
    val speedLimit: Long = 0,
    val category: String = Category.OTHER,
    /** epoch millis; null = start as soon as a slot is free */
    val scheduledAt: Long? = null,
    val wifiOnly: Boolean = false,
    val error: String? = null,
    /** http | hls | torrent */
    val kind: String = "http",
    val infoHash: String? = null,
    val peers: Int = 0,
    val seeds: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
) {
    val statusEnum: Status get() = runCatching { Status.valueOf(status) }.getOrDefault(Status.QUEUED)
    val progress: Float
        get() = if (totalBytes > 0) (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
    val isActive: Boolean get() = statusEnum == Status.RUNNING || statusEnum == Status.QUEUED
}

@Entity(tableName = "parts", primaryKeys = ["downloadId", "partIndex"])
data class PartEntity(
    val downloadId: Long,
    val partIndex: Int,
    val start: Long,
    /** inclusive; -1 = until end of stream (unknown size) */
    val end: Long,
    val downloaded: Long = 0,
) {
    val length: Long get() = if (end >= start && end >= 0) end - start + 1 else -1
    val done: Boolean get() = length >= 0 && downloaded >= length
    val progress: Float
        get() = if (length > 0) (downloaded.toFloat() / length).coerceIn(0f, 1f) else 0f
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id")
    fun observe(id: Long): Flow<DownloadEntity?>

    @Query("SELECT * FROM downloads WHERE id = :id")
    suspend fun get(id: Long): DownloadEntity?

    @Insert
    suspend fun insert(d: DownloadEntity): Long

    @Update
    suspend fun update(d: DownloadEntity)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM parts WHERE downloadId = :id ORDER BY partIndex ASC")
    suspend fun parts(id: Long): List<PartEntity>

    @Query("SELECT * FROM parts WHERE downloadId = :id ORDER BY partIndex ASC")
    fun observeParts(id: Long): Flow<List<PartEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertParts(parts: List<PartEntity>)

    @Update
    suspend fun updatePart(part: PartEntity)

    @Query("DELETE FROM parts WHERE downloadId = :id")
    suspend fun deleteParts(id: Long)

    @Query("SELECT * FROM downloads WHERE status = 'QUEUED' ORDER BY createdAt ASC")
    suspend fun queued(): List<DownloadEntity>

    @Query("SELECT COUNT(*) FROM downloads WHERE status = 'RUNNING'")
    suspend fun runningCount(): Int
}

@Database(entities = [DownloadEntity::class, PartEntity::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun downloads(): DownloadDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "cdm-pro.db")
                .fallbackToDestructiveMigration()
                .build()
    }
}
