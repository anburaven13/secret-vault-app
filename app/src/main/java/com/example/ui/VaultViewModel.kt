package com.example.ui

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.database.HiddenPhoto
import com.example.data.database.SecuredApp
import com.example.data.database.VaultConfig
import com.example.data.repository.VaultRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File

data class AppItem(
    val packageName: String,
    val appName: String,
    val isSecured: Boolean,
    val iconBitmap: Bitmap? = null
)

sealed interface AuthState {
    object Unauthenticated : AuthState
    object DecoyAuthenticated : AuthState
    object MasterAuthenticated : AuthState
    data class Error(val message: String) : AuthState
}

class VaultViewModel(
    private val context: Context,
    private val repository: VaultRepository
) : ViewModel() {

    // Vault Configuration flow
    val vaultConfig: StateFlow<VaultConfig> = repository.vaultConfigFlow
        .map { it ?: VaultConfig() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = VaultConfig()
        )

    // Hidden Photos
    val hiddenPhotos: StateFlow<List<HiddenPhoto>> = repository.allHiddenPhotos
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val albums: StateFlow<List<String>> = repository.allAlbums
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Secured app packages in Room db
    private val securedApps: StateFlow<List<SecuredApp>> = repository.securedAppsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Installed Apps List Flow
    private val _installedApps = MutableStateFlow<List<AppItem>>(emptyList())
    val installedApps: StateFlow<List<AppItem>> = combine(
        _installedApps,
        securedApps
    ) { allApps, locked ->
        val lockedPackages = locked.map { it.packageName }.toSet()
        allApps.map { app ->
            app.copy(isSecured = lockedPackages.contains(app.packageName))
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    // Auth & Decoy state
    private val _authState = MutableStateFlow<AuthState>(AuthState.Unauthenticated)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    // Status / Message State
    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    init {
        // Ensure configuration is created/fetched
        viewModelScope.launch {
            repository.getOrCreateConfig()
            loadInstalledApps()
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    // Attempt PIN verification
    fun verifyPin(enteredPin: String) {
        val config = vaultConfig.value
        when {
            enteredPin == config.masterPin -> {
                _authState.value = AuthState.MasterAuthenticated
                _statusMessage.value = "Welcome to Master Vault"
            }
            config.isDecoyEnabled && enteredPin == config.decoyPin -> {
                _authState.value = AuthState.DecoyAuthenticated
                _statusMessage.value = "Welcome to Safe Space"
            }
            else -> {
                _statusMessage.value = "Incorrect PIN code"
            }
        }
    }

    fun bypassAuthForDemo() {
        _authState.value = AuthState.MasterAuthenticated
    }

    // Set config values
    fun saveVaultSettings(
        masterPin: String,
        isBiometricEnabled: Boolean,
        isDecoyEnabled: Boolean,
        decoyPin: String
    ) {
        viewModelScope.launch {
            val current = vaultConfig.value
            val update = current.copy(
                masterPin = masterPin,
                isBiometricEnabled = isBiometricEnabled,
                isDecoyEnabled = isDecoyEnabled,
                decoyPin = decoyPin,
                isFirstLaunch = false
            )
            repository.saveConfig(update)
            _statusMessage.value = "Security settings updated successfully"
        }
    }

    fun completeFirstLaunch(masterPin: String, isBiometricEnabled: Boolean) {
        viewModelScope.launch {
            val update = VaultConfig(
                masterPin = masterPin,
                isBiometricEnabled = isBiometricEnabled,
                isDecoyEnabled = false,
                isFirstLaunch = false
            )
            repository.saveConfig(update)
            _authState.value = AuthState.MasterAuthenticated
            _statusMessage.value = "Vault successfully created!"
        }
    }

    fun resetAuthentication() {
        _authState.value = AuthState.Unauthenticated
    }

    // Photos Handling
    fun hidePhoto(uri: Uri) {
        viewModelScope.launch {
            val originalName = getFileName(uri) ?: "photo_${System.currentTimeMillis()}.jpg"
            val success = repository.importPhoto(uri, originalName)
            if (success) {
                _statusMessage.value = "Photo securely imported into your Private Album"
            } else {
                _statusMessage.value = "Failed to import photo"
            }
        }
    }

    fun unhidePhoto(photo: HiddenPhoto) {
        viewModelScope.launch {
            // Restore file by exporting to app cache directory first to showcase restoring capabilities
            val restoreDir = File(context.cacheDir, "restored_photos").apply { mkdirs() }
            val destFile = File(restoreDir, photo.originalName)
            val success = repository.exportPhoto(photo.id, destFile)
            if (success) {
                repository.deletePhoto(photo.id)
                _statusMessage.value = "Photo restored back to: ${destFile.name}"
            } else {
                _statusMessage.value = "Failed to restore photo"
            }
        }
    }

    fun deletePhotoPermanently(photo: HiddenPhoto) {
        viewModelScope.launch {
            val success = repository.deletePhoto(photo.id)
            if (success) {
                _statusMessage.value = "Photo deleted permanently from Vault"
            } else {
                _statusMessage.value = "Failed to delete photo"
            }
        }
    }

    // App Hiding/Securing Management
    fun toggleAppSecureState(app: AppItem) {
        viewModelScope.launch {
            if (app.isSecured) {
                repository.unlockApp(app.packageName)
                _statusMessage.value = "${app.appName} is now unlocked"
            } else {
                repository.lockApp(app.packageName, app.appName)
                _statusMessage.value = "${app.appName} is now secured in the vault"
            }
        }
    }

    // Helper to get name of photo from Uri
    private fun getFileName(uri: Uri): String? {
        var result: String? = null
        if (uri.scheme == "content") {
            val cursor = context.contentResolver.query(uri, null, null, null, null)
            try {
                if (cursor != null && cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) {
                        result = cursor.getString(index)
                    }
                }
            } finally {
                cursor?.close()
            }
        }
        if (result == null) {
            result = uri.path
            val cut = result?.lastIndexOf('/') ?: -1
            if (cut != -1) {
                result = result?.substring(cut + 1)
            }
        }
        return result
    }

    // Fetch and load list of launchable user apps on device
    private fun loadInstalledApps() {
        viewModelScope.launch {
            val list = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                val pm = context.packageManager
                val mainIntent = android.content.Intent(android.content.Intent.ACTION_MAIN, null).apply {
                    addCategory(android.content.Intent.CATEGORY_LAUNCHER)
                }
                val resolveInfos = pm.queryIntentActivities(mainIntent, 0)
                val appList = mutableListOf<AppItem>()
                val processedPackages = mutableSetOf<String>()

                for (resolveInfo in resolveInfos) {
                    val activityInfo = resolveInfo.activityInfo ?: continue
                    val packageName = activityInfo.packageName ?: continue
                    
                    // Prevent listing duplicates
                    if (processedPackages.contains(packageName)) continue
                    processedPackages.add(packageName)

                    // Do not display ourself in the hide list to avoid locking loops!
                    if (packageName == context.packageName) continue

                    val label = resolveInfo.loadLabel(pm).toString()
                    var bitmap: Bitmap? = null
                    try {
                        val drawable = resolveInfo.loadIcon(pm)
                        if (drawable is BitmapDrawable) {
                            bitmap = drawable.bitmap
                        } else {
                            // Create simple bitmap from drawable
                            val width = drawable.intrinsicWidth.coerceAtLeast(1)
                            val height = drawable.intrinsicHeight.coerceAtLeast(1)
                            val b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                            val canvas = android.graphics.Canvas(b)
                            drawable.setBounds(0, 0, canvas.width, canvas.height)
                            drawable.draw(canvas)
                            bitmap = b
                        }
                    } catch (e: Exception) {
                        // Ignore icon generation exceptions
                    }

                    appList.add(
                        AppItem(
                            packageName = packageName,
                            appName = label,
                            isSecured = false,
                            iconBitmap = bitmap
                        )
                    )
                }
                appList.sortedBy { it.appName.lowercase() }
            }
            _installedApps.value = list
        }
    }
}

class VaultViewModelFactory(
    private val context: Context,
    private val repository: VaultRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(VaultViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return VaultViewModel(context, repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
