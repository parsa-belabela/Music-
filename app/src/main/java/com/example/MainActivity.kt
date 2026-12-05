package com.example

import android.Manifest
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AppLanguage
import com.example.ui.screens.MainScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.MusicPlayerViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: MusicPlayerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        splashScreen.setOnExitAnimationListener { splashScreenView ->
            splashScreenView.remove()
        }
        super.onCreate(savedInstanceState)
        handleNotificationIntent(intent)
        
        // Configure complete edge-to-edge rendering with transparent system UI overlays
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.decorView.setBackgroundColor(AndroidColor.parseColor("#060812"))
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        // Lock hardware display pipeline to maximum supported refresh rate (120Hz / 144Hz)
        applyMaxRefreshRate()

        setContent {
            val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
            val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()

            // Request necessary permissions at startup
            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { permissions ->
                val audioGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    permissions[Manifest.permission.READ_MEDIA_AUDIO] == true
                } else {
                    permissions[Manifest.permission.READ_EXTERNAL_STORAGE] == true
                }
                if (audioGranted) {
                    viewModel.scanDeviceLibrary()
                }
            }

            LaunchedEffect(Unit) {
                val permissionsToRequest = mutableListOf<String>()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
                    permissionsToRequest.add(Manifest.permission.READ_MEDIA_AUDIO)
                } else {
                    permissionsToRequest.add(Manifest.permission.READ_EXTERNAL_STORAGE)
                }

                permissionLauncher.launch(permissionsToRequest.toTypedArray())
            }

            MyApplicationTheme(
                appTheme = appSettings.theme,
                accentColor = Color(appSettings.customAccentColor)
            ) {
                // Ensure base layout direction is LTR for audio controls and sliders,
                // while individual text items and list rows handle localized text flow.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    AuraStartupPreloaderWrapper(
                        localTracks = allTracks,
                        isPersian = appSettings.language == AppLanguage.PERSIAN
                    ) {
                        MainScreen(
                            viewModel = viewModel,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applyMaxRefreshRate()
    }

    private fun applyMaxRefreshRate() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val currentDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    display
                } else {
                    @Suppress("DEPRECATION")
                    window.windowManager.defaultDisplay
                }
                val currentMode = currentDisplay?.mode
                val bestMode = currentDisplay?.supportedModes
                    ?.filter { mode ->
                        currentMode == null || (mode.physicalWidth == currentMode.physicalWidth && mode.physicalHeight == currentMode.physicalHeight)
                    }
                    ?.maxByOrNull { it.refreshRate }
                if (bestMode != null && window.attributes.preferredDisplayModeId != bestMode.modeId) {
                    window.attributes = window.attributes.apply {
                        preferredDisplayModeId = bestMode.modeId
                    }
                }
            } catch (_: Exception) {}
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: android.content.Intent?) {
        if (intent?.getBooleanExtra("EXPAND_NOW_PLAYING", false) == true) {
            viewModel.isNowPlayingExpanded.value = true
        }
    }

    override fun onDestroy() {
        super.onDestroy()
    }
}

