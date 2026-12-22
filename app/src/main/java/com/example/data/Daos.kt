package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProxyNodeDao {
    @Query("SELECT * FROM proxy_nodes ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<ProxyNodeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(nodes: List<ProxyNodeEntity>)

    @Update
    suspend fun update(node: ProxyNodeEntity)

    @Query("UPDATE proxy_nodes SET isSelected = :selected")
    suspend fun setAllSelected(selected: Boolean)

    @Query("DELETE FROM proxy_nodes WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM proxy_nodes")
    suspend fun deleteAll()
}

@Dao
interface SelectorGroupDao {
    @Query("SELECT * FROM selector_groups ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<SelectorGroupEntity>>

    @Query("SELECT COUNT(*) FROM selector_groups")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(groups: List<SelectorGroupEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(group: SelectorGroupEntity): Long

    @Update
    suspend fun update(group: SelectorGroupEntity)

    @Query("DELETE FROM selector_groups WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomById(id: Long)

    @Query("DELETE FROM selector_groups")
    suspend fun deleteAll()
}

@Dao
interface TotpProfileDao {
    @Query("SELECT * FROM totp_profiles ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<TotpProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(profile: TotpProfileEntity): Long

    @Query("DELETE FROM totp_profiles WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ProfileSettingsDao {
    @Query("SELECT * FROM profile_settings WHERE id = 1")
    fun observe(): Flow<ProfileSettingsEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(settings: ProfileSettingsEntity)
}
