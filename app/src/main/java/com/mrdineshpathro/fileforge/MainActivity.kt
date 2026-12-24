package com.mrdineshpathro.fileforge

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.mrdineshpathro.fileforge.core.datastore.PreferencesRepository
import com.mrdineshpathro.fileforge.ui.navigation.FileForgeRoot
import com.mrdineshpathro.fileforge.ui.navigation.Routes
import com.mrdineshpathro.fileforge.ui.theme.FileForgeTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var preferences: PreferencesRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { preferences.loading.value }
        enableEdgeToEdge()
        val openUpdate = intent?.getBooleanExtra(EXTRA_OPEN_UPDATE, false) == true
        setContent {
            val loading by preferences.loading.collectAsState()
            if (loading) {
                // The splash screen is still covering this frame.
                Box(Modifier.fillMaxSize())
            } else {
                val prefs by preferences.prefs.collectAsState()
                FileForgeTheme(
                    mode = prefs.themeMode,
                    accent = prefs.accentColor
                ) {
                    FileForgeRoot(
                        startDestination = if (prefs.onboardingDone) {
                            Routes.DASHBOARD
                        } else {
                            Routes.ONBOARDING
                        },
                        openUpdateOnStart = openUpdate
                    )
                }
            }
        }
    }

    companion object {
        const val EXTRA_OPEN_UPDATE = "com.mrdineshpathro.fileforge.OPEN_UPDATE"
    }
}
