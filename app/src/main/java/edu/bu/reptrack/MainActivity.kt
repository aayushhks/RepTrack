package edu.bu.reptrack

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.bu.reptrack.ui.AppViewModel
import edu.bu.reptrack.ui.RepTrackApp
import edu.bu.reptrack.ui.theme.RepTrackTheme
import edu.bu.reptrack.ui.theme.isDark
import edu.bu.reptrack.ui.units.LocalUnits

/** The only activity. All screens are composables inside [RepTrackApp]. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val appViewModel: AppViewModel = viewModel(factory = AppViewModel.Factory)
            val themeMode by appViewModel.themeMode.collectAsStateWithLifecycle()
            val units by appViewModel.units.collectAsStateWithLifecycle()
            val dark = themeMode.isDark()

            // The clock and battery icons follow the app's theme, not the phone's, so they
            // stay readable when the app is dark and the phone is light (or the other way round).
            DisposableEffect(dark) {
                val style = if (dark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }

            RepTrackTheme(darkTheme = dark) {
                // Every screen formats weights, heights and distances with the units picked in settings.
                CompositionLocalProvider(LocalUnits provides units) {
                    RepTrackApp(appViewModel = appViewModel)
                }
            }
        }
    }
}
