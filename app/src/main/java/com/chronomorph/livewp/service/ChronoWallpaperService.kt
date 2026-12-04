package com.chronomorph.livewp.service

import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.chronomorph.livewp.engine.ChronoLiveCanvas
import com.chronomorph.livewp.engine.WallpaperRepository
import com.chronomorph.livewp.ui.theme.ChronoMorphTheme

class ChronoWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = ChronoEngine()

    private inner class ChronoEngine : Engine(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

        private val lifecycleRegistry = LifecycleRegistry(this)
        private val store = ViewModelStore()
        private val savedStateController = SavedStateRegistryController.create(this)
        private var composeView: ComposeView? = null

        override val lifecycle: Lifecycle get() = lifecycleRegistry
        override val viewModelStore: ViewModelStore get() = store
        override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            savedStateController.performRestore(null)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

            composeView = ComposeView(this@ChronoWallpaperService).apply {
                setViewTreeLifecycleOwner(this@ChronoEngine)
                setViewTreeViewModelStoreOwner(this@ChronoEngine)
                setViewTreeSavedStateRegistryOwner(this@ChronoEngine)
                setContent {
                    ChronoMorphTheme {
                        val config by WallpaperRepository.configFlow.collectAsState()
                        ChronoLiveCanvas(
                            config = config,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            if (visible) {
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
            } else {
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            }
        }

        override fun onDestroy() {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
            store.clear()
            composeView = null
            super.onDestroy()
        }
    }
}
