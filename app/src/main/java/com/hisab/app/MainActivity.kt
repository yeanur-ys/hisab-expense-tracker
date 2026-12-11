package com.hisab.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.hisab.app.backup.drive.DriveSync
import kotlinx.coroutines.launch
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hisab.app.data.prefs.ThemeMode
import com.hisab.app.ui.HisabNavigation
import com.hisab.app.ui.components.LocalSettings
import com.hisab.app.ui.theme.HisabTheme

class MainActivity : ComponentActivity() {
    /** Picks up changes made on your other phones each time the app comes to the front. */
    override fun onStart() {
        super.onStart()
        val container = (application as HisabApp).container
        lifecycleScope.launch {
            val drive = container.settings.current().drive
            if (drive.email != null && drive.autoBackup) DriveSync.now(this@MainActivity)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: AppViewModel = viewModel()
            val loaded by vm.settings.collectAsStateWithLifecycle()
            // Wait for saved settings (a few milliseconds) so the theme doesn't flash.
            val settings = loaded ?: return@setContent
            val dark = when (settings.theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            LaunchedEffect(dark) {
                val transparent = android.graphics.Color.TRANSPARENT
                enableEdgeToEdge(
                    statusBarStyle = if (dark) {
                        SystemBarStyle.dark(transparent)
                    } else {
                        SystemBarStyle.light(transparent, transparent)
                    },
                )
            }
            HisabTheme(dark = dark, accentIndex = settings.accent) {
                CompositionLocalProvider(LocalSettings provides settings) {
                    HisabNavigation(vm)
                }
            }
        }
    }
}
