package com.myvault.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [SpaceEntity::class, TagEntity::class, EntryEntity::class, EntryTagCrossRef::class],
    version = 3,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun spaceDao(): SpaceDao
    abstract fun tagDao(): TagDao
    abstract fun entryDao(): EntryDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        /**
         * Lossless v1 -> v2 migration:
         * - Adds normalizedKey (trim + ASCII-only A-Z -> a-z), nullable spaceId, and scopeKey.
         * - Existing v1 tags become Global tags (spaceId = NULL, scopeKey = '').
         * - Any legacy v1 tags colliding under the identity policy are deduplicated cleanly
         *   (keeping earliest createdAt, then id) with entry_tags links remapped losslessly.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                data class LegacyTag(
                    val id: String,
                    val name: String,
                    val color: String,
                    val textColor: String,
                    val reusable: Int,
                    val createdAt: Long,
                )

                val legacyTags = mutableListOf<LegacyTag>()
                db.query(
                    "SELECT id, name, color, textColor, reusable, createdAt FROM tags ORDER BY createdAt ASC, id ASC"
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        legacyTags.add(
                            LegacyTag(
                                id = cursor.getString(0),
                                name = cursor.getString(1),
                                color = cursor.getString(2),
                                textColor = cursor.getString(3),
                                reusable = cursor.getInt(4),
                                createdAt = cursor.getLong(5),
                            )
                        )
                    }
                }

                val survivingByKey = LinkedHashMap<String, LegacyTag>()
                val idRemap = HashMap<String, String>()
                for (row in legacyTags) {
                    val cleanName = TagIdentity.normalizeDisplayName(row.name)
                    val key = TagIdentity.normalizeKey(cleanName)
                    val existing = survivingByKey[key]
                    if (existing == null) {
                        survivingByKey[key] = row.copy(name = cleanName)
                        idRemap[row.id] = row.id
                    } else {
                        idRemap[row.id] = existing.id
                    }
                }

                val existingEntryTags = mutableListOf<Pair<String, String>>()
                db.query("SELECT entryId, tagId FROM entry_tags").use { cursor ->
                    while (cursor.moveToNext()) {
                        val entryId = cursor.getString(0)
                        val oldTagId = cursor.getString(1)
                        val mappedTagId = idRemap[oldTagId] ?: oldTagId
                        existingEntryTags.add(entryId to mappedTagId)
                    }
                }

                // Recreate entry_tags after tags so foreign key constraints stay satisfied.
                db.execSQL("DROP TABLE entry_tags")
                db.execSQL("DROP TABLE tags")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tags` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `normalizedKey` TEXT NOT NULL,
                        `spaceId` TEXT,
                        `scopeKey` TEXT NOT NULL,
                        `color` TEXT NOT NULL,
                        `textColor` TEXT NOT NULL,
                        `reusable` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`spaceId`) REFERENCES `spaces`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_scopeKey_normalizedKey` ON `tags` (`scopeKey`, `normalizedKey`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_tags_spaceId` ON `tags` (`spaceId`)"
                )

                for ((key, row) in survivingByKey) {
                    db.execSQL(
                        """
                        INSERT INTO `tags` (`id`, `name`, `normalizedKey`, `spaceId`, `scopeKey`, `color`, `textColor`, `reusable`, `createdAt`)
                        VALUES (?, ?, ?, NULL, '', ?, ?, ?, ?)
                        """.trimIndent(),
                        arrayOf<Any>(
                            row.id,
                            row.name,
                            key,
                            row.color,
                            row.textColor,
                            row.reusable,
                            row.createdAt,
                        ),
                    )
                }

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `entry_tags` (
                        `entryId` TEXT NOT NULL,
                        `tagId` TEXT NOT NULL,
                        PRIMARY KEY(`entryId`, `tagId`),
                        FOREIGN KEY(`entryId`) REFERENCES `entries`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`tagId`) REFERENCES `tags`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_entry_tags_entryId` ON `entry_tags` (`entryId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_entry_tags_tagId` ON `entry_tags` (`tagId`)"
                )

                for ((entryId, tagId) in existingEntryTags) {
                    db.execSQL(
                        "INSERT OR IGNORE INTO `entry_tags` (`entryId`, `tagId`) VALUES (?, ?)",
                        arrayOf<Any>(entryId, tagId),
                    )
                }
            }
        }


        /**
         * Lossless v2 -> v3 migration:
         * - Adds `entries.sortOrder` (default 0) and composite index `(spaceId, sortOrder)`.
         * - Deterministically backfills `sortOrder` per `(spaceId, pinned)` ordered by
         *   `updatedAt DESC, id ASC` without mutating `updatedAt`.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `entries` ADD COLUMN `sortOrder` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_entries_spaceId_sortOrder` ON `entries` (`spaceId`, `sortOrder`)"
                )
                val nextByGroup = HashMap<Pair<String, Int>, Int>()
                val updates = mutableListOf<Pair<Int, String>>()
                db.query(
                    "SELECT id, spaceId, pinned FROM `entries` ORDER BY spaceId ASC, pinned DESC, updatedAt DESC, id ASC"
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getString(0)
                        val spaceId = cursor.getString(1)
                        val pinned = cursor.getInt(2)
                        val key = spaceId to pinned
                        val order = nextByGroup[key] ?: 0
                        nextByGroup[key] = order + 1
                        updates.add(order to id)
                    }
                }
                for ((order, id) in updates) {
                    db.execSQL(
                        "UPDATE `entries` SET `sortOrder` = ? WHERE `id` = ?",
                        arrayOf<Any>(order, id),
                    )
                }
            }
        }

        /** All data lives only in this on-device SQLite database — nothing is sent anywhere. */
        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "myvault.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
    }
}
