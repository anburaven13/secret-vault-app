package com.example.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "vault_config")
data class VaultConfig(
    @PrimaryKey val id: Int = 1,
    val masterPin: String = "1234", // Default initial PIN
    val isBiometricEnabled: Boolean = false,
    val isDecoyEnabled: Boolean = false,
    val decoyPin: String = "0000", // Default decoy PIN
    val isFirstLaunch: Boolean = true
)

@Entity(tableName = "hidden_photos")
data class HiddenPhoto(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val originalName: String,
    val internalPath: String,
    val addedTimestamp: Long = System.currentTimeMillis(),
    val size: Long = 0,
    val albumName: String = "Default"
)

@Entity(tableName = "secured_apps")
data class SecuredApp(
    @PrimaryKey val packageName: String,
    val appName: String,
    val addedTimestamp: Long = System.currentTimeMillis()
)
