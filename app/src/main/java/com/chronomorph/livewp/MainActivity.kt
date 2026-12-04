package com.chronomorph.livewp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.chronomorph.livewp.engine.WallpaperRepository
import com.chronomorph.livewp.ui.ChronoMainScreen
import com.chronomorph.livewp.ui.theme.ChronoMorphTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        lifecycleScope.launch {
            WallpaperRepository.loadInitial(this@MainActivity)
        }

        setContent {
            ChronoMorphTheme {
                ChronoMainScreen()
            }
        }
    }
}
