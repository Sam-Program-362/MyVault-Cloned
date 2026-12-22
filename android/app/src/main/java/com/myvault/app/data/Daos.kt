package com.myvault.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface SpaceDao {
    @Query("SELECT * FROM spaces ORDER BY sortOrder ASC, createdAt ASC")
    fun observeAll(): Flow<List<SpaceEntity>>

    @Query("SELECT * FROM spaces ORDER BY sortOrder ASC, createdAt ASC")
    suspend fun getAll(): List<SpaceEntity>

    @Query("UPDATE spaces SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: String, sortOrder: Int)

    @Transaction
    suspend fun updateSortOrders(orderedIds: List<String>) {
        orderedIds.forEachIndexed { index, id -> updateSortOrder(id, index) }
    }

    @Upsert
    suspend fun upsert(space: SpaceEntity)

    @Update
    suspend fun update(space: SpaceEntity)

    @Query("DELETE FROM spaces WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT COUNT(*) FROM entries WHERE spaceId = :spaceId")
    suspend fun entryCount(spaceId: String): Int
}

@Dao
interface TagDao {
    @Query("SELECT * FROM tags ORDER BY name ASC")
    fun observeAll(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags ORDER BY name ASC")
    suspend fun getAll(): List<TagEntity>

    @Query("SELECT * FROM tags WHERE scopeKey = :scopeKey AND normalizedKey = :normalizedKey LIMIT 1")
    suspend fun findByScopeAndKey(scopeKey: String, normalizedKey: String): TagEntity?

    @Query(
        "SELECT * FROM tags WHERE normalizedKey = :normalizedKey " +
            "AND ((:spaceId IS NOT NULL AND spaceId = :spaceId) OR spaceId IS NULL) " +
            "ORDER BY CASE WHEN spaceId IS NOT NULL THEN 0 ELSE 1 END LIMIT 1",
    )
    suspend fun findBestForSpace(spaceId: String?, normalizedKey: String): TagEntity?

    suspend fun findByName(name: String, spaceId: String? = null): TagEntity? =
        findByScopeAndKey(TagIdentity.scopeKey(spaceId), TagIdentity.normalizeKey(name))

    @Upsert
    suspend fun upsert(tag: TagEntity)

    @Update
    suspend fun update(tag: TagEntity)

    @Query("DELETE FROM tags WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface EntryDao {
    @Query(
        "SELECT * FROM entries WHERE (:spaceId IS NULL OR spaceId = :spaceId) " +
            "AND (:query IS NULL OR title LIKE '%' || :query || '%' OR content LIKE '%' || :query || '%') " +
            "ORDER BY pinned DESC, sortOrder ASC, updatedAt DESC",
    )
    fun observeFiltered(spaceId: String?, query: String?): Flow<List<EntryEntity>>

    @Query("SELECT * FROM entries WHERE id = :id")
    suspend fun getById(id: String): EntryEntity?

    @Upsert
    suspend fun upsert(entry: EntryEntity)

    @Update
    suspend fun update(entry: EntryEntity): Int

    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT * FROM entries ORDER BY spaceId ASC, pinned DESC, sortOrder ASC, updatedAt DESC")
    suspend fun getAll(): List<EntryEntity>

    @Query("SELECT COALESCE(MIN(sortOrder), 0) FROM entries WHERE spaceId = :spaceId AND pinned = :pinned")
    suspend fun minSortOrder(spaceId: String, pinned: Boolean): Int

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM entries WHERE spaceId = :spaceId AND pinned = :pinned")
    suspend fun maxSortOrder(spaceId: String, pinned: Boolean): Int

    @Query("UPDATE entries SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: String, sortOrder: Int)

    @Transaction
    suspend fun updateSortOrders(orderedIds: List<String>) {
        orderedIds.forEachIndexed { index, id -> updateSortOrder(id, index) }
    }

    @Query("SELECT * FROM entry_tags WHERE entryId = :entryId")
    suspend fun tagRefsForEntry(entryId: String): List<EntryTagCrossRef>

    @Query("SELECT * FROM entry_tags")
    suspend fun allTagRefs(): List<EntryTagCrossRef>

    @Query("SELECT * FROM entry_tags")
    fun observeAllTagRefs(): Flow<List<EntryTagCrossRef>>

    @Query("DELETE FROM entry_tags WHERE entryId = :entryId AND tagId = :tagId")
    suspend fun removeTagRef(entryId: String, tagId: String)

    @Query(
        "SELECT tags.* FROM tags INNER JOIN entry_tags ON tags.id = entry_tags.tagId " +
            "WHERE entry_tags.entryId = :entryId",
    )
    suspend fun tagsForEntry(entryId: String): List<TagEntity>

    @Query("DELETE FROM entry_tags WHERE entryId = :entryId")
    suspend fun clearTags(entryId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addTagRef(ref: EntryTagCrossRef)

    @Transaction
    suspend fun setTags(entryId: String, tagIds: List<String>) {
        clearTags(entryId)
        tagIds.forEach { addTagRef(EntryTagCrossRef(entryId, it)) }
    }
}
