package com.example.data.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface VaultDao {
    @Query("SELECT * FROM vault_config WHERE id = 1 LIMIT 1")
    fun getVaultConfigFlow(): Flow<VaultConfig?>

    @Query("SELECT * FROM vault_config WHERE id = 1 LIMIT 1")
    suspend fun getVaultConfigSync(): VaultConfig?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveVaultConfig(config: VaultConfig)

    // Hidden photos
    @Query("SELECT * FROM hidden_photos ORDER BY addedTimestamp DESC")
    fun getAllHiddenPhotos(): Flow<List<HiddenPhoto>>

    @Query("SELECT DISTINCT albumName FROM hidden_photos")
    fun getAllAlbums(): Flow<List<String>>

    @Query("SELECT * FROM hidden_photos WHERE albumName = :albumName ORDER BY addedTimestamp DESC")
    fun getPhotosByAlbum(albumName: String): Flow<List<HiddenPhoto>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHiddenPhoto(photo: HiddenPhoto): Long

    @Query("DELETE FROM hidden_photos WHERE id = :id")
    suspend fun deleteHiddenPhotoById(id: Long)

    @Query("SELECT * FROM hidden_photos WHERE id = :id LIMIT 1")
    suspend fun getPhotoById(id: Long): HiddenPhoto?

    // Secured Apps
    @Query("SELECT * FROM secured_apps ORDER BY appName ASC")
    fun getAllSecuredApps(): Flow<List<SecuredApp>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSecuredApp(app: SecuredApp)

    @Query("DELETE FROM secured_apps WHERE packageName = :packageName")
    suspend fun removeSecuredApp(packageName: String)

    @Query("SELECT COUNT(*) FROM secured_apps WHERE packageName = :packageName")
    suspend fun isAppSecured(packageName: String): Int
}
