package com.example.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import coil.compose.rememberAsyncImagePainter
import com.example.data.database.HiddenPhoto
import com.example.data.database.VaultConfig
import com.example.utils.BiometricHelper
import java.io.File

// Sophisticated Dark Premium Theme Colors
val PremiumSlate = Color(0xFE0F172A)
val PremiumCardBg = Color(0xFE1E293B)
val PremiumAccent = Color(0xFE38BDF8)
val PremiumAccentLight = Color(0xFE7DD3FC)
val PremiumBorder = Color(0xFE334155)
val DecoyGreen = Color(0xFE10B981)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultApp(
    viewModel: VaultViewModel,
    activity: FragmentActivity
) {
    val config by viewModel.vaultConfig.collectAsState()
    val authState by viewModel.authState.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    // Navigation and screen selector
    var currentTab by remember { mutableStateOf("photos") }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = PremiumSlate
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = PremiumSlate,
            bottomBar = {
                if (authState is AuthState.MasterAuthenticated || authState is AuthState.DecoyAuthenticated) {
                    NavigationBar(
                        containerColor = PremiumCardBg,
                        tonalElevation = 8.dp,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        NavigationBarItem(
                            selected = currentTab == "photos",
                            onClick = { currentTab = "photos" },
                            icon = { Icon(Icons.Outlined.PhotoLibrary, contentDescription = "Hidden Photos") },
                            label = { Text("Hidden Album") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = PremiumSlate,
                                selectedTextColor = PremiumAccent,
                                indicatorColor = PremiumAccent,
                                unselectedIconColor = Color.LightGray,
                                unselectedTextColor = Color.LightGray
                            )
                        )
                        // Decoy Safe mode does hide entire applications, hence only show locked apps inside Master mode
                        if (authState is AuthState.MasterAuthenticated) {
                            NavigationBarItem(
                                selected = currentTab == "apps",
                                onClick = { currentTab = "apps" },
                                icon = { Icon(Icons.Outlined.AppBlocking, contentDescription = "App Hiding") },
                                label = { Text("Secure Apps") },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = PremiumSlate,
                                    selectedTextColor = PremiumAccent,
                                    indicatorColor = PremiumAccent,
                                    unselectedIconColor = Color.LightGray,
                                    unselectedTextColor = Color.LightGray
                                )
                            )
                        }
                        NavigationBarItem(
                            selected = currentTab == "settings",
                            onClick = { currentTab = "settings" },
                            icon = { Icon(Icons.Outlined.Security, contentDescription = "Settings & Decoys") },
                            label = { Text("Security") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = PremiumSlate,
                                selectedTextColor = PremiumAccent,
                                indicatorColor = PremiumAccent,
                                unselectedIconColor = Color.LightGray,
                                unselectedTextColor = Color.LightGray
                            )
                        )
                    }
                }
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                when {
                    config.isFirstLaunch -> {
                        FirstLaunchScreen(viewModel)
                    }
                    authState == AuthState.Unauthenticated -> {
                        AuthScreen(viewModel, activity, config)
                    }
                    else -> {
                        // User Authenticated
                        when (currentTab) {
                            "photos" -> PhotosScreen(viewModel)
                            "apps" -> {
                                if (authState is AuthState.MasterAuthenticated) {
                                    AppsScreen(viewModel)
                                } else {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("Access Denied in Decoy Mode", color = Color.Red)
                                    }
                                }
                            }
                            "settings" -> SettingsScreen(viewModel, authState is AuthState.MasterAuthenticated)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FirstLaunchScreen(viewModel: VaultViewModel) {
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var biometricEnabled by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    val biometricsAvailable = remember { BiometricHelper.isBiometricAvailable(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Security,
            contentDescription = "Shield Icon",
            tint = PremiumAccent,
            modifier = Modifier.size(72.dp)
        )
        
        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Welcome to Secure Vault",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center
        )

        Text(
            text = "Create your secure master master PIN. This PIN will disguise, lock and encrypt your private database information.",
            fontSize = 14.sp,
            color = Color.LightGray,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 12.dp)
        )

        Spacer(modifier = Modifier.height(24.dp))

        OutlinedTextField(
            value = pin,
            onValueChange = { if (it.length <= 8) pin = it },
            label = { Text("Choose Master PIN (4-8 digits)", color = Color.LightGray) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            visualTransformation = PasswordVisualTransformation(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = PremiumAccent,
                unfocusedBorderColor = PremiumBorder,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("choose_pin_input"),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = confirmPin,
            onValueChange = { if (it.length <= 8) confirmPin = it },
            label = { Text("Confirm Master PIN", color = Color.LightGray) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            visualTransformation = PasswordVisualTransformation(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = PremiumAccent,
                unfocusedBorderColor = PremiumBorder,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("confirm_pin_input"),
            singleLine = true
        )

        if (errorText != null) {
            Text(
                text = errorText!!,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (biometricsAvailable) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(PremiumCardBg)
                    .clickable { biometricEnabled = !biometricEnabled }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Fingerprint, contentDescription = "Biometrics", tint = PremiumAccent)
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Enable Biometric Lock", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("Use finger/face for instant secure unlocking", color = Color.LightGray, fontSize = 12.sp)
                }
                Switch(
                    checked = biometricEnabled,
                    onCheckedChange = { biometricEnabled = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = PremiumAccent)
                )
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        Button(
            onClick = {
                if (pin.length < 4) {
                    errorText = "PIN must be at least 4 digits"
                } else if (pin != confirmPin) {
                    errorText = "PINs do not match"
                } else {
                    viewModel.completeFirstLaunch(pin, biometricEnabled)
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = PremiumAccent),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .testTag("setup_submit_button"),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("Create Security Vault", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PremiumSlate)
        }
    }
}

@Composable
fun AuthScreen(
    viewModel: VaultViewModel,
    activity: FragmentActivity,
    config: VaultConfig
) {
    var enteredPin by remember { mutableStateOf("") }
    val context = LocalContext.current

    val tryBiometrics = {
        if (config.isBiometricEnabled && BiometricHelper.isBiometricAvailable(context)) {
            BiometricHelper.showBiometricPrompt(
                activity = activity,
                onSuccess = {
                    viewModel.bypassAuthForDemo()
                },
                onError = { _, _ -> },
                onFailed = {}
            )
        }
    }

    // Proactively launch biometric check on display
    LaunchedEffect(Unit) {
        tryBiometrics()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Safe spaced top header
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 40.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = "Secured",
                tint = PremiumAccent,
                modifier = Modifier.size(64.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Vault Encrypted",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = "Input secure key to gain access",
                fontSize = 14.sp,
                color = Color.Gray
            )
        }

        // Numeric Keypad & Input Box
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            // Stars input indicator
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Display filled or empty circles based on character length
                repeat(4.coerceAtLeast(enteredPin.length)) { index ->
                    val isFilled = index < enteredPin.length
                    Box(
                        modifier = Modifier
                            .padding(8.dp)
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(if (isFilled) PremiumAccent else PremiumBorder)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Keypad Layout (3 columns)
            val keys = listOf(
                "1", "2", "3",
                "4", "5", "6",
                "7", "8", "9",
                "C", "0", "OK"
            )

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.width(300.dp)
            ) {
                items(keys) { key ->
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(PremiumCardBg)
                            .clickable {
                                when (key) {
                                    "C" -> if (enteredPin.isNotEmpty()) enteredPin = enteredPin.dropLast(1)
                                    "OK" -> {
                                        viewModel.verifyPin(enteredPin)
                                        enteredPin = ""
                                    }
                                    else -> {
                                        if (enteredPin.length < 8) enteredPin += key
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (key == "C") {
                            Icon(Icons.Default.Backspace, contentDescription = "Clear", tint = Color.LightGray)
                        } else {
                            Text(
                                text = key,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (key == "OK") PremiumAccent else Color.White
                            )
                        }
                    }
                }
            }
        }

        // Quick Auth Biometric Trigger at the bottom
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(bottom = 20.dp)
        ) {
            if (config.isBiometricEnabled && BiometricHelper.isBiometricAvailable(context)) {
                IconButton(
                    onClick = { tryBiometrics() },
                    modifier = Modifier
                        .size(64.dp)
                        .background(PremiumAccent.copy(alpha = 0.15f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Fingerprint,
                        contentDescription = "Trigger Biometric",
                        tint = PremiumAccent,
                        modifier = Modifier.size(36.dp)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Tap to scan finger", color = Color.LightGray, fontSize = 12.sp)
            } else {
                Spacer(modifier = Modifier.height(64.dp))
            }
        }
    }
}

@Composable
fun PhotosScreen(viewModel: VaultViewModel) {
    val photos by viewModel.hiddenPhotos.collectAsState()
    val context = LocalContext.current

    // Media Picker for safe imports
    val pickMedia = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                viewModel.hidePhoto(uri)
            }
        }
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Secure Photo Vault",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = "Albums isolated from Android gallery app",
                    fontSize = 12.sp,
                    color = Color.LightGray
                )
            }

            Button(
                onClick = {
                    pickMedia.launch(
                        PickVisualMediaRequest(
                            ActivityResultContracts.PickVisualMedia.ImageOnly
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = PremiumAccent),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Add Photos", tint = PremiumSlate)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Import", color = PremiumSlate, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        if (photos.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(PremiumCardBg),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Collections,
                        contentDescription = "Empty",
                        tint = Color.DarkGray,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "No hidden photos inside vault",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Photos imported through Secure Vault are hidden away from external gallery scanning.",
                        color = Color.LightGray,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(photos) { photo ->
                    PhotoGridItem(photo, viewModel)
                }
            }
        }
    }
}

@Composable
fun PhotoGridItem(photo: HiddenPhoto, viewModel: VaultViewModel) {
    var showViewer by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .clickable { showViewer = true }
    ) {
        val file = File(photo.internalPath)
        if (file.exists()) {
            Image(
                painter = rememberAsyncImagePainter(model = file),
                contentDescription = photo.originalName,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.DarkGray),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.BrokenImage, contentDescription = "File Missing", tint = Color.LightGray)
            }
        }
    }

    if (showViewer) {
        Dialog(
            onDismissRequest = { showViewer = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.95f))
            ) {
                val file = File(photo.internalPath)
                if (file.exists()) {
                    Image(
                        painter = rememberAsyncImagePainter(model = file),
                        contentDescription = photo.originalName,
                        modifier = Modifier
                            .fillMaxSize()
                            .align(Alignment.Center),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Box(
                        modifier = Modifier.align(Alignment.Center),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "File is missing or corrupted", color = Color.Red)
                    }
                }

                // Header bar overlay
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { showViewer = false },
                        modifier = Modifier.background(Color.Black.copy(alpha = 0.5f), CircleShape)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }

                    Text(
                        text = photo.originalName,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 16.dp),
                        textAlign = TextAlign.Center
                    )

                    var showMenu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.background(Color.Black.copy(alpha = 0.5f), CircleShape)
                        ) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More options", tint = Color.White)
                        }

                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                            modifier = Modifier.background(PremiumCardBg)
                        ) {
                            DropdownMenuItem(
                                text = { Text("Unhide & Restore", color = Color.White) },
                                leadingIcon = { Icon(Icons.Default.Restore, contentDescription = "Restore", tint = PremiumAccent) },
                                onClick = {
                                    viewModel.unhidePhoto(photo)
                                    showMenu = false
                                    showViewer = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete Permanently", color = Color.Red) },
                                leadingIcon = { Icon(Icons.Default.DeleteForever, contentDescription = "Delete", tint = Color.Red) },
                                onClick = {
                                    viewModel.deletePhotoPermanently(photo)
                                    showMenu = false
                                    showViewer = false
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppsScreen(viewModel: VaultViewModel) {
    val apps by viewModel.installedApps.collectAsState()
    val context = LocalContext.current
    var activeSubTab by remember { mutableStateOf("launcher") } // "launcher" or "manage"
    var searchKeyword by remember { mutableStateOf("") }

    val securedAppsOnly = remember(apps) {
        apps.filter { it.isSecured }
    }

    val filteredForManagement = remember(apps, searchKeyword) {
        if (searchKeyword.isEmpty()) {
            apps
        } else {
            apps.filter { it.appName.contains(searchKeyword, ignoreCase = true) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = "Secure App Vault",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Text(
            text = "Launch locked apps securely or customize your list",
            fontSize = 12.sp,
            color = Color.LightGray
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Subtabs for Drawer / Locker management
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(PremiumBorder.copy(alpha = 0.5f))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { activeSubTab = "launcher" },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (activeSubTab == "launcher") PremiumAccent else Color.Transparent,
                    contentColor = if (activeSubTab == "launcher") PremiumSlate else Color.White
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.RocketLaunch, contentDescription = "Launchpad", modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("App Drawer", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }

            Button(
                onClick = { activeSubTab = "manage" },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (activeSubTab == "manage") PremiumAccent else Color.Transparent,
                    contentColor = if (activeSubTab == "manage") PremiumSlate else Color.White
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Settings, contentDescription = "Settings", modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("App Locker", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        if (activeSubTab == "launcher") {
            // APP DRAWER / LAUNCHER Tab
            if (securedAppsOnly.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(PremiumCardBg)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.AppBlocking,
                            contentDescription = "No Apps",
                            tint = Color.DarkGray,
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            "Your Secure Drawer is Empty",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Head over to 'App Locker' tab to add applications. Secured apps will be accessible only from this Vault drawer.",
                            color = Color.LightGray,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                Text(
                    text = "Tap on any application to launch instantly:",
                    color = PremiumAccentLight,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(securedAppsOnly) { app ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(PremiumCardBg)
                                .clickable {
                                    try {
                                        val launchIntent = context.packageManager.getLaunchIntentForPackage(app.packageName)
                                        if (launchIntent != null) {
                                            context.startActivity(launchIntent)
                                        } else {
                                            // Fallback/Warning if direct launcher activity not exposed
                                            android.widget.Toast.makeText(context, "Cannot launch ${app.appName} directly", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    } catch (e: Exception) {
                                        android.widget.Toast.makeText(context, "Launch failed: ${e.localizedMessage}", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .padding(12.dp)
                        ) {
                            if (app.iconBitmap != null) {
                                Image(
                                    bitmap = app.iconBitmap.asImageBitmap(),
                                    contentDescription = app.appName,
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color.DarkGray),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.AppShortcut, contentDescription = "App Icon", tint = Color.White)
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = app.appName,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(2.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Open", tint = PremiumAccent, modifier = Modifier.size(10.dp))
                                Spacer(modifier = Modifier.width(2.dp))
                                Text("Open", color = PremiumAccent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        } else {
            // APP LOCK MANAGEMENT Tab
            OutlinedTextField(
                value = searchKeyword,
                onValueChange = { searchKeyword = it },
                placeholder = { Text("Search system apps...", color = Color.Gray) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search", tint = Color.Gray) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PremiumAccent,
                    unfocusedBorderColor = PremiumBorder,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (filteredForManagement.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No applications found on device", color = Color.LightGray)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredForManagement) { app ->
                        AppRowItem(app) {
                            viewModel.toggleAppSecureState(app)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppRowItem(app: AppItem, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(PremiumCardBg)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (app.iconBitmap != null) {
            Image(
                bitmap = app.iconBitmap.asImageBitmap(),
                contentDescription = app.appName,
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
        } else {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.DarkGray),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.AppShortcut, contentDescription = "App Icon", tint = Color.White)
            }
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.appName,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
            Text(
                text = if (app.isSecured) "Secured - Biometrics active" else "Unsecured",
                color = if (app.isSecured) PremiumAccent else Color.Gray,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        IconButton(onClick = onToggle) {
            Icon(
                imageVector = if (app.isSecured) Icons.Filled.Lock else Icons.Filled.LockOpen,
                contentDescription = "Toggle Lock",
                tint = if (app.isSecured) PremiumAccent else Color.LightGray
            )
        }
    }
}

@Composable
fun SettingsScreen(
    viewModel: VaultViewModel,
    isMaster: Boolean
) {
    val config by viewModel.vaultConfig.collectAsState()
    var masterPin by remember { mutableStateOf(config.masterPin) }
    var decoyPin by remember { mutableStateOf(config.decoyPin) }
    var decoyEnabled by remember { mutableStateOf(config.isDecoyEnabled) }
    var biometricEnabled by remember { mutableStateOf(config.isBiometricEnabled) }

    val context = LocalContext.current
    val biometricsPossible = remember { BiometricHelper.isBiometricAvailable(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            text = "Vault Core Security",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Text(
            text = "Manage dual-mode decoy logins and hardware verification settings",
            fontSize = 12.sp,
            color = Color.LightGray
        )

        Spacer(modifier = Modifier.height(24.dp))

        // System Mode Indicator
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(if (isMaster) PremiumAccent.copy(alpha = 0.15f) else DecoyGreen.copy(alpha = 0.2f))
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isMaster) Icons.Default.AdminPanelSettings else Icons.Default.Key,
                    contentDescription = "Mode Status",
                    tint = if (isMaster) PremiumAccent else DecoyGreen,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = if (isMaster) "Master Administrator Mode" else "Disguise Decoy Mode",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isMaster) "Full control of secure files and managed app lockers" else "Restrained sandbox mode for decoy validation display",
                        color = Color.LightGray,
                        fontSize = 11.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Authentication Options",
            fontWeight = FontWeight.Bold,
            color = Color.White,
            fontSize = 16.sp
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = masterPin,
            onValueChange = { if (it.length <= 8) masterPin = it },
            label = { Text("Master PIN Lock (4-8 digits)", color = Color.LightGray) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = PremiumAccent,
                unfocusedBorderColor = PremiumBorder,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            ),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = isMaster
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Biometric toggle
        if (biometricsPossible) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(PremiumCardBg)
                    .clickable(enabled = isMaster) { biometricEnabled = !biometricEnabled }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Fingerprint, contentDescription = "Biometrics", tint = PremiumAccent)
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Biometric Sign-In", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("Verify with finger/face directly", color = Color.LightGray, fontSize = 11.sp)
                }
                Switch(
                    checked = biometricEnabled,
                    onCheckedChange = { biometricEnabled = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = PremiumAccent),
                    enabled = isMaster
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Decoy system options
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Decoy Mode Disguise", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp)
                Text("Set alternative PIN leading to fake/decoy space", color = Color.LightGray, fontSize = 11.sp)
            }
            Switch(
                checked = decoyEnabled,
                onCheckedChange = { decoyEnabled = it },
                colors = SwitchDefaults.colors(checkedThumbColor = PremiumAccent),
                enabled = isMaster
            )
        }

        if (decoyEnabled) {
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = decoyPin,
                onValueChange = { if (it.length <= 8) decoyPin = it },
                label = { Text("Decoy PIN Lock (must differ from Master)", color = Color.LightGray) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PremiumAccent,
                    unfocusedBorderColor = PremiumBorder,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = isMaster
            )
        }

        Spacer(modifier = Modifier.height(32.dp))

        if (isMaster) {
            Button(
                onClick = {
                    viewModel.saveVaultSettings(
                        masterPin = masterPin,
                        isBiometricEnabled = biometricEnabled,
                        isDecoyEnabled = decoyEnabled,
                        decoyPin = decoyPin
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = PremiumAccent),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Apply & Lock Vault Settings", fontWeight = FontWeight.Bold, color = PremiumSlate)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedButton(
            onClick = { viewModel.resetAuthentication() },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.LightGray),
            border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.Default.ExitToApp, contentDescription = "Lock Now")
            Spacer(modifier = Modifier.width(6.dp))
            Text("Lock Vault Immediately")
        }
    }
}
