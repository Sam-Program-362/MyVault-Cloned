package com.myvault.app.data

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppDatabaseMigrationTest {

    @Test
    fun migration1To2DeduplicatesCollidingTagsRemapsLinksAndEnforcesUniqueScopeKey() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val dbName = "migration_test_v1_to_v2.db"
        context.deleteDatabase(dbName)

        val helper =
            FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(dbName)
                    .callback(
                        object : SupportSQLiteOpenHelper.Callback(1) {
                            override fun onCreate(db: SupportSQLiteDatabase) {
                                db.execSQL(
                                    """
                                    CREATE TABLE `spaces` (
                                        `id` TEXT NOT NULL,
                                        `name` TEXT NOT NULL,
                                        `description` TEXT,
                                        `icon` TEXT NOT NULL,
                                        `color` TEXT NOT NULL,
                                        `sortOrder` INTEGER NOT NULL,
                                        `createdAt` INTEGER NOT NULL,
                                        PRIMARY KEY(`id`)
                                    )
                                    """.trimIndent()
                                )
                                db.execSQL(
                                    """
                                    CREATE TABLE `tags` (
                                        `id` TEXT NOT NULL,
                                        `name` TEXT NOT NULL,
                                        `color` TEXT NOT NULL,
                                        `textColor` TEXT NOT NULL,
                                        `reusable` INTEGER NOT NULL,
                                        `createdAt` INTEGER NOT NULL,
                                        PRIMARY KEY(`id`)
                                    )
                                    """.trimIndent()
                                )
                                db.execSQL(
                                    """
                                    CREATE TABLE `entries` (
                                        `id` TEXT NOT NULL,
                                        `spaceId` TEXT NOT NULL,
                                        `title` TEXT NOT NULL,
                                        `content` TEXT NOT NULL,
                                        `coverImagePath` TEXT,
                                        `pinned` INTEGER NOT NULL,
                                        `createdAt` INTEGER NOT NULL,
                                        `updatedAt` INTEGER NOT NULL,
                                        PRIMARY KEY(`id`),
                                        FOREIGN KEY(`spaceId`) REFERENCES `spaces`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                                    )
                                    """.trimIndent()
                                )
                                db.execSQL("CREATE INDEX `index_entries_spaceId` ON `entries` (`spaceId`)")
                                db.execSQL(
                                    """
                                    CREATE TABLE `entry_tags` (
                                        `entryId` TEXT NOT NULL,
                                        `tagId` TEXT NOT NULL,
                                        PRIMARY KEY(`entryId`, `tagId`),
                                        FOREIGN KEY(`entryId`) REFERENCES `entries`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                                        FOREIGN KEY(`tagId`) REFERENCES `tags`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                                    )
                                    """.trimIndent()
                                )
                                db.execSQL("CREATE INDEX `index_entry_tags_entryId` ON `entry_tags` (`entryId`)")
                                db.execSQL("CREATE INDEX `index_entry_tags_tagId` ON `entry_tags` (`tagId`)")

                                db.execSQL(
                                    "INSERT INTO spaces VALUES ('s1', 'Work', NULL, '📁', '#6366F1', 0, 10)"
                                )
                                db.execSQL(
                                    "INSERT INTO entries VALUES ('e1', 's1', 'Note 1', 'Body', NULL, 0, 10, 10)"
                                )
                                db.execSQL(
                                    "INSERT INTO tags VALUES ('t1', 'Work', '#6366F1', '#FFFFFF', 1, 100)"
                                )
                                db.execSQL(
                                    "INSERT INTO tags VALUES ('t2', '  work  ', '#EC4899', '#FFFFFF', 1, 200)"
                                )
                                db.execSQL(
                                    "INSERT INTO tags VALUES ('t3', 'Café', '#10B981', '#FFFFFF', 1, 300)"
                                )
                                db.execSQL(
                                    "INSERT INTO tags VALUES ('t4', 'CAFÉ', '#F59E0B', '#FFFFFF', 1, 400)"
                                )
                                db.execSQL("INSERT INTO entry_tags VALUES ('e1', 't2')")
                            }

                            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                        }
                    )
                    .build()
            )
        helper.writableDatabase.close()
        helper.close()

        val roomDb =
            Room.databaseBuilder(context, AppDatabase::class.java, dbName)
                .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
                .allowMainThreadQueries()
                .build()

        try {
            val allTags = roomDb.tagDao().getAll()
            assertEquals(3, allTags.size)

            val workTag = roomDb.tagDao().findByScopeAndKey(TagIdentity.GLOBAL_SCOPE_KEY, "work")
            assertNotNull(workTag)
            assertEquals("t1", workTag?.id)
            assertEquals("Work", workTag?.name)

            val entryTags = roomDb.entryDao().tagsForEntry("e1")
            assertEquals(listOf("t1"), entryTags.map { it.id })

            // Non-ASCII uppercase É stays distinct from lowercase é.
            assertNotNull(roomDb.tagDao().findByScopeAndKey(TagIdentity.GLOBAL_SCOPE_KEY, "café"))
            assertNotNull(roomDb.tagDao().findByScopeAndKey(TagIdentity.GLOBAL_SCOPE_KEY, "cafÉ"))

            // Same key in a Local space is allowed alongside Global and takes precedence in that space.
            val localWork = TagEntity(id = "t_local", name = "WORK", spaceId = "s1", createdAt = 500L)
            roomDb.tagDao().upsert(localWork)
            val best = roomDb.tagDao().findBestForSpace("s1", "work")
            assertEquals("t_local", best?.id)

            // Inserting a duplicate Global tag with the same normalizedKey must fail at DB layer.
            try {
                roomDb.openHelper.writableDatabase.execSQL(
                    "INSERT INTO tags VALUES ('t_dup', 'WORK', 'work', NULL, '', '#6366F1', '#FFFFFF', 1, 600)"
                )
                fail("Expected SQLiteConstraintException for duplicate (scopeKey, normalizedKey)")
            } catch (_: SQLiteConstraintException) {
                // Expected DB-layer enforcement.
            }
        } finally {
            roomDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun migration2To3BackfillsSortOrderDeterministicallyWithoutMutatingUpdatedAt() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val dbName = "migration_test_v2_to_v3.db"
        context.deleteDatabase(dbName)

        val helper =
            FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(dbName)
                    .callback(
                        object : SupportSQLiteOpenHelper.Callback(2) {
                            override fun onCreate(db: SupportSQLiteDatabase) {
                                db.execSQL(
                                    """
                                    CREATE TABLE `spaces` (
                                        `id` TEXT NOT NULL,
                                        `name` TEXT NOT NULL,
                                        `description` TEXT,
                                        `icon` TEXT NOT NULL,
                                        `color` TEXT NOT NULL,
                                        `sortOrder` INTEGER NOT NULL,
                                        `createdAt` INTEGER NOT NULL,
                                        PRIMARY KEY(`id`)
                                    )
                                    """.trimIndent()
                                )
                                db.execSQL(
                                    """
                                    CREATE TABLE `tags` (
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
                                db.execSQL("CREATE UNIQUE INDEX `index_tags_scopeKey_normalizedKey` ON `tags` (`scopeKey`, `normalizedKey`)")
                                db.execSQL("CREATE INDEX `index_tags_spaceId` ON `tags` (`spaceId`)")
                                db.execSQL(
                                    """
                                    CREATE TABLE `entries` (
                                        `id` TEXT NOT NULL,
                                        `spaceId` TEXT NOT NULL,
                                        `title` TEXT NOT NULL,
                                        `content` TEXT NOT NULL,
                                        `coverImagePath` TEXT,
                                        `pinned` INTEGER NOT NULL,
                                        `createdAt` INTEGER NOT NULL,
                                        `updatedAt` INTEGER NOT NULL,
                                        PRIMARY KEY(`id`),
                                        FOREIGN KEY(`spaceId`) REFERENCES `spaces`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                                    )
                                    """.trimIndent()
                                )
                                db.execSQL("CREATE INDEX `index_entries_spaceId` ON `entries` (`spaceId`)")
                                db.execSQL(
                                    """
                                    CREATE TABLE `entry_tags` (
                                        `entryId` TEXT NOT NULL,
                                        `tagId` TEXT NOT NULL,
                                        PRIMARY KEY(`entryId`, `tagId`),
                                        FOREIGN KEY(`entryId`) REFERENCES `entries`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                                        FOREIGN KEY(`tagId`) REFERENCES `tags`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                                    )
                                    """.trimIndent()
                                )
                                db.execSQL("CREATE INDEX `index_entry_tags_entryId` ON `entry_tags` (`entryId`)")
                                db.execSQL("CREATE INDEX `index_entry_tags_tagId` ON `entry_tags` (`tagId`)")

                                db.execSQL("INSERT INTO spaces VALUES ('s1', 'Work', NULL, '💼', '#4F46E5', 0, 10)")
                                // Pinned entries: p_newer (updated 500) before p_older (updated 300)
                                db.execSQL("INSERT INTO entries VALUES ('p_older', 's1', 'Pin Old', '', NULL, 1, 100, 300)")
                                db.execSQL("INSERT INTO entries VALUES ('p_newer', 's1', 'Pin New', '', NULL, 1, 100, 500)")
                                // Unpinned entries with tie on updatedAt=400 (u_a before u_b by id ASC), then u_old=200
                                db.execSQL("INSERT INTO entries VALUES ('u_b', 's1', 'Unpinned B', '', NULL, 0, 100, 400)")
                                db.execSQL("INSERT INTO entries VALUES ('u_a', 's1', 'Unpinned A', '', NULL, 0, 100, 400)")
                                db.execSQL("INSERT INTO entries VALUES ('u_old', 's1', 'Unpinned Old', '', NULL, 0, 100, 200)")
                            }

                            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                        }
                    )
                    .build()
            )
        helper.writableDatabase.close()
        helper.close()

        val roomDb =
            Room.databaseBuilder(context, AppDatabase::class.java, dbName)
                .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
                .allowMainThreadQueries()
                .build()

        try {
            val initial = roomDb.entryDao().observeFiltered("s1", null).first()
            assertEquals(listOf("p_newer", "p_older", "u_a", "u_b", "u_old"), initial.map { it.id })
            assertEquals(listOf(0, 1, 0, 1, 2), initial.map { it.sortOrder })
            assertEquals(500L, initial.first { it.id == "p_newer" }.updatedAt)
            assertEquals(200L, initial.first { it.id == "u_old" }.updatedAt)

            // Reorder unpinned entries manually without mutating updatedAt
            roomDb.entryDao().updateSortOrders(listOf("u_old", "u_b", "u_a"))
            val afterReorder = roomDb.entryDao().observeFiltered("s1", null).first()
            assertEquals(listOf("p_newer", "p_older", "u_old", "u_b", "u_a"), afterReorder.map { it.id })
            assertEquals(200L, afterReorder.first { it.id == "u_old" }.updatedAt)
        } finally {
            roomDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
