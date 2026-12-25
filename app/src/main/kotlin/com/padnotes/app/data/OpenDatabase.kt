package com.padnotes.app.data

import android.content.Context
import android.util.Log
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import java.io.File
import java.util.UUID

/** [onDamaged] is called after a damaged database file was replaced by a new, empty one. */
fun openPadDatabase(context: Context, name: String = PadDatabase.FILE, onDamaged: () -> Unit = {}): PadDatabase =
    Room.databaseBuilder(context, PadDatabase::class.java, name)
        .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
        .addMigrations(LIBRARY, PDF, TEXT)
        .openHelperFactory { config ->
            val callback = KeepDamagedFile(config.callback, onDamaged)
            FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration.builder(config.context).name(config.name).callback(callback).build(),
            )
        }
        .build()

/** Version 1 had a single page. It becomes the first page of a notebook. */
private val LIBRARY = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Room turns foreign keys on after migrating. Were they on, dropping "page" would delete all ink.
        val foreignKeys = db.query("PRAGMA foreign_keys").use { it.moveToFirst() && it.getInt(0) == 1 }
        check(!foreignKeys) { "Foreign keys must be off while migrating" }

        db.execSQL("CREATE TABLE `folder` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE TABLE `notebook` (`id` TEXT NOT NULL, `folderId` TEXT, `title` TEXT NOT NULL, `favorite` INTEGER NOT NULL, `lastPageId` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deletedAt` INTEGER, PRIMARY KEY(`id`), FOREIGN KEY(`folderId`) REFERENCES `folder`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )")
        db.execSQL("CREATE INDEX `index_notebook_folderId` ON `notebook` (`folderId`)")

        val notebook = UUID.randomUUID().toString()
        db.execSQL(
            "INSERT INTO notebook SELECT ?, NULL, 'My notes', 0, NULL, MIN(createdAt), MAX(updatedAt), NULL FROM page HAVING COUNT(*) > 0",
            arrayOf(notebook),
        )

        db.execSQL("CREATE TABLE `page_new` (`id` TEXT NOT NULL, `notebookId` TEXT NOT NULL, `position` INTEGER NOT NULL, `width` REAL NOT NULL, `height` REAL NOT NULL, `template` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deletedAt` INTEGER, PRIMARY KEY(`id`), FOREIGN KEY(`notebookId`) REFERENCES `notebook`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL(
            "INSERT INTO page_new SELECT id, ?, (SELECT COUNT(*) FROM page q WHERE q.rowid < page.rowid), width, height, 'blank', createdAt, updatedAt, NULL FROM page",
            arrayOf(notebook),
        )
        db.execSQL("DROP TABLE page")
        db.execSQL("ALTER TABLE page_new RENAME TO page")
        db.execSQL("CREATE INDEX `index_page_notebookId_position` ON `page` (`notebookId`, `position`)")
    }
}

/** Version 3 adds files, which pages can show. Existing pages show none. */
private val PDF = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE `asset` (`id` TEXT NOT NULL, `sha256` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `fileName` TEXT NOT NULL, `byteSize` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE UNIQUE INDEX `index_asset_sha256` ON `asset` (`sha256`)")
        db.execSQL("ALTER TABLE `page` ADD COLUMN `pdfAssetId` TEXT DEFAULT NULL REFERENCES `asset`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION")
        db.execSQL("ALTER TABLE `page` ADD COLUMN `pdfPageIndex` INTEGER DEFAULT NULL")
        db.execSQL("CREATE INDEX `index_page_pdfAssetId` ON `page` (`pdfAssetId`)")
    }
}

/** Version 4 adds what was read from the ink. Nothing has been read yet. */
private val TEXT = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE `page_text` (`pageId` TEXT NOT NULL, `reader` TEXT NOT NULL, `sourceUpdatedAt` INTEGER NOT NULL, PRIMARY KEY(`pageId`), FOREIGN KEY(`pageId`) REFERENCES `page`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE TABLE `text_line` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `pageId` TEXT NOT NULL, `inkKey` INTEGER NOT NULL, `text` TEXT NOT NULL, `searchable` TEXT NOT NULL, `left` REAL NOT NULL, `top` REAL NOT NULL, `right` REAL NOT NULL, `bottom` REAL NOT NULL, FOREIGN KEY(`pageId`) REFERENCES `page_text`(`pageId`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX `index_text_line_pageId` ON `text_line` (`pageId`)")
    }
}

/** Android's own reaction to a damaged database is to delete it. This moves it aside instead. */
private class KeepDamagedFile(private val room: SupportSQLiteOpenHelper.Callback, private val onDamaged: () -> Unit) :
    SupportSQLiteOpenHelper.Callback(room.version) {
    override fun onConfigure(db: SupportSQLiteDatabase) = room.onConfigure(db)
    override fun onCreate(db: SupportSQLiteDatabase) = room.onCreate(db)
    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) =
        room.onUpgrade(db, oldVersion, newVersion)
    override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) =
        room.onDowngrade(db, oldVersion, newVersion)
    override fun onOpen(db: SupportSQLiteDatabase) = room.onOpen(db)

    override fun onCorruption(db: SupportSQLiteDatabase) {
        val path = db.path ?: return
        runCatching { db.close() }
        val aside = "$path.damaged-${System.currentTimeMillis()}"
        for (part in listOf("", "-wal", "-shm")) {
            val file = File(path + part)
            if (file.exists() && !file.renameTo(File(aside + part))) Log.e("PadDatabase", "Could not move ${file.name}")
        }
        Log.e("PadDatabase", "The database is damaged and was moved to $aside")
        onDamaged()
    }
}
