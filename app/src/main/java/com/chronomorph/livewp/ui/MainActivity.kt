package com.chronomorph.livewp.ui

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import com.chronomorph.livewp.ui.screens.EditorScreen
import com.chronomorph.livewp.ui.theme.ChronoMorphTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)

        setContent {
            ChronoMorphTheme {
                EditorScreen(
                    onSetWallpaper = { setLiveWallpaper() }
                )
            }
        }
    }

    private fun setLiveWallpaper() {
        val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
            putExtra(
                WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                ComponentName(this@MainActivity, com.chronomorph.livewp.service.ChronoMorphWallpaperService::class.java)
            )
        }
        try {
            startActivity(intent)
        } catch (e: Exception) {
            // Fallback for some OEMs
            val fallback = Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)
            startActivity(fallback)
        }
    }
}

@Composable
fun ChronoMorphTheme(content: @Composable () -> Unit) {
    val darkScheme = darkColorScheme(
        primary = Color(0xFF00E5FF),
        onPrimary = Color.Black,
        secondary = Color(0xFFBB86FC),
        background = Color(0xFF0A0A0F),
        surface = Color(0xFF12121A),
        onBackground = Color(0xFFE0E0E0),
        onSurface = Color(0xFFE0E0E0),
        surfaceVariant = Color(0xFF1E1E2A)
    )
    MaterialTheme(
        colorScheme = darkScheme,
        content = content
    )
}
