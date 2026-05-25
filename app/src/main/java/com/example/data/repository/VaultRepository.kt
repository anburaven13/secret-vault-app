package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.data.database.HiddenPhoto
import com.example.data.database.SecuredApp
import com.example.data.database.VaultConfig
import com.example.data.database.VaultDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID

class VaultRepository(
    private val context: Context,
    private val vaultDao: VaultDao
) {
    val vaultConfigFlow: Flow<VaultConfig?> = vaultDao.getVaultConfigFlow()
    val allHiddenPhotos: Flow<List<HiddenPhoto>> = vaultDao.getAllHiddenPhotos()
    val allAlbums: Flow<List<String>> = vaultDao.getAllAlbums()
    val securedAppsFlow: Flow<List<SecuredApp>> = vaultDao.getAllSecuredApps()

    // Ensure .nomedia is written to private photo vault folder so other galleries never scan it
    private val vaultDir: File by lazy {
        val dir = File(context.filesDir, "media_vault").apply {
            if (!exists()) {
                mkdirs()
            }
        }
        val nomediaFile = File(dir, ".nomedia")
        if (!nomediaFile.exists()) {
            nomediaFile.createNewFile()
        }
        dir
    }

    suspend fun getOrCreateConfig(): VaultConfig = withContext(Dispatchers.IO) {
        val existing = vaultDao.getVaultConfigSync()
        if (existing == null) {
            val newConfig = VaultConfig()
            vaultDao.saveVaultConfig(newConfig)
            newConfig
        } else {
            existing
        }
    }

    suspend fun saveConfig(config: VaultConfig) = withContext(Dispatchers.IO) {
        vaultDao.saveVaultConfig(config)
    }

    // Import a photo to vault
    suspend fun importPhoto(uri: Uri, originalName: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val inputStream: InputStream? = resolver.openInputStream(uri)
            if (inputStream != null) {
                // Generate secure isolated filename
                val uniqueFileName = "img_" + UUID.randomUUID().toString() + ".vault"
                val destFile = File(vaultDir, uniqueFileName)
                
                // Copy stream to secure folder
                FileOutputStream(destFile).use { outStream ->
                    inputStream.copyTo(outStream)
                }

                // Add record to database
                val photo = HiddenPhoto(
                    originalName = originalName,
                    internalPath = destFile.absolutePath,
                    size = destFile.length()
                )
                vaultDao.insertHiddenPhoto(photo)
                
                // Attempt to delete original file if it's a content URI, though typically
                // Android won't let us delete from system gallery without system confirmation.
                // We'll instruct the user to delete it from gallery or request media store delete.
                true
            } else {
                false
            }
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    // Export photo back (saves to public downloads or similar folder, of course inside app's cache or external downloads)
    suspend fun exportPhoto(id: Long, exportDestFile: File): Boolean = withContext(Dispatchers.IO) {
        try {
            val photoRecord = vaultDao.getPhotoById(id) ?: return@withContext false
            val srcFile = File(photoRecord.internalPath)
            if (srcFile.exists()) {
                srcFile.inputStream().use { input ->
                    exportDestFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                true
            } else {
                false
            }
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    // Delete photo completely
    suspend fun deletePhoto(id: Long): Boolean = withContext(Dispatchers.IO) {
        try {
            val photoRecord = vaultDao.getPhotoById(id) ?: return@withContext false
            val file = File(photoRecord.internalPath)
            if (file.exists()) {
                file.delete()
            }
            vaultDao.deleteHiddenPhotoById(id)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    // Secured Apps Management
    suspend fun lockApp(packageName: String, appName: String) = withContext(Dispatchers.IO) {
        vaultDao.insertSecuredApp(SecuredApp(packageName = packageName, appName = appName))
    }

    suspend fun unlockApp(packageName: String) = withContext(Dispatchers.IO) {
        vaultDao.removeSecuredApp(packageName)
    }

    suspend fun isAppLocked(packageName: String): Boolean = withContext(Dispatchers.IO) {
        vaultDao.isAppSecured(packageName) > 0
    }
}
