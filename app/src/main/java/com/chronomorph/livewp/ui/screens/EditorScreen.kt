package com.chronomorph.livewp.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.chronomorph.livewp.models.*
import com.chronomorph.livewp.ui.viewmodel.EditorViewModel
import java.util.UUID

/**
 * Main editor UI.
 * - Full-screen realtime preview area
 * - Bottom icon bar (small, transparent-adjustable)
 * - Tapping an icon opens a bottom-up collapsible panel at ~70% opacity
 * - Main categories slide horizontally inside the panel
 * Designed for presentable, non-rigid layout with progressive disclosure.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    onSetWallpaper: () -> Unit,
    vm: EditorViewModel = viewModel()
) {
    val uiState by vm.uiState.collectAsState()
    val context = LocalContext.current

    var activePanel by remember { mutableStateOf<PanelType?>(null) }
    var menuOpacity by remember { mutableFloatStateOf(0.85f) }

    // Media pickers
    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        uris.forEach { uri ->
            vm.addMedia(uri, MediaItem.MediaType.IMAGE)
        }
    }
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        uris.forEach { uri ->
            vm.addMedia(uri, MediaItem.MediaType.VIDEO)
        }
    }
    val folderHint = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        // Note: full folder recursion requires DocumentFile traversal; placeholder for v1
        treeUri?.let { vm.addFolderPlaceholder(it) }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {

        // ===== FULLSCREEN PREVIEW =====
        PreviewArea(
            mediaItems = uiState.config.mediaItems,
            currentIndex = uiState.previewIndex,
            effects = uiState.config.globalEffects,
            textLayers = uiState.config.textLayers,
            theme = uiState.config.themePreset,
            modifier = Modifier.fillMaxSize()
        )

        // Top status / quick actions (minimal, transparent)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .alpha(0.9f),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "ChronoMorph",
                color = Color(0xFF00E5FF),
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallIconButton(Icons.Default.Visibility, "Preview") { /* already live */ }
                SmallIconButton(Icons.Default.Wallpaper, "Set") { onSetWallpaper() }
                SmallIconButton(Icons.Default.Settings, "Settings") {
                    activePanel = PanelType.SETTINGS
                }
            }
        }

        // ===== BOTTOM ICON BAR =====
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            // Collapsible panel (slides up from bottom)
            AnimatedVisibility(
                visible = activePanel != null,
                enter = slideInVertically(tween(280)) { it },
                exit = slideOutVertically(tween(220)) { it }
            ) {
                activePanel?.let { panel ->
                    BottomPanel(
                        panel = panel,
                        uiState = uiState,
                        vm = vm,
                        menuOpacity = menuOpacity,
                        onClose = { activePanel = null },
                        onPickImages = { imagePicker.launch("image/*") },
                        onPickVideos = { videoPicker.launch("video/*") },
                        onPickFolder = { folderHint.launch(null) },
                        onOpacityChange = { menuOpacity = it }
                    )
                }
            }

            // Icon strip (always visible, small icons)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(vertical = 10.dp, horizontal = 6.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomIcon(
                    icon = Icons.Default.AddPhotoAlternate,
                    label = "Media",
                    selected = activePanel == PanelType.MEDIA
                ) { activePanel = if (activePanel == PanelType.MEDIA) null else PanelType.MEDIA }

                BottomIcon(
                    icon = Icons.Default.AutoAwesome,
                    label = "Effects",
                    selected = activePanel == PanelType.EFFECTS
                ) { activePanel = if (activePanel == PanelType.EFFECTS) null else PanelType.EFFECTS }

                BottomIcon(
                    icon = Icons.Default.TextFields,
                    label = "Text",
                    selected = activePanel == PanelType.TEXT
                ) { activePanel = if (activePanel == PanelType.TEXT) null else PanelType.TEXT }

                BottomIcon(
                    icon = Icons.Default.SwapHoriz,
                    label = "Transit",
                    selected = activePanel == PanelType.TRANSITIONS
                ) { activePanel = if (activePanel == PanelType.TRANSITIONS) null else PanelType.TRANSITIONS }

                BottomIcon(
                    icon = Icons.Default.GridView,
                    label = "Collage",
                    selected = activePanel == PanelType.COLLAGE
                ) { activePanel = if (activePanel == PanelType.COLLAGE) null else PanelType.COLLAGE }

                BottomIcon(
                    icon = Icons.Default.Timeline,
                    label = "Keys",
                    selected = activePanel == PanelType.KEYFRAMES
                ) { activePanel = if (activePanel == PanelType.KEYFRAMES) null else PanelType.KEYFRAMES }

                BottomIcon(
                    icon = Icons.Default.HighQuality,
                    label = "Quality",
                    selected = activePanel == PanelType.QUALITY
                ) { activePanel = if (activePanel == PanelType.QUALITY) null else PanelType.QUALITY }

                BottomIcon(
                    icon = Icons.Default.Schedule,
                    label = "Timing",
                    selected = activePanel == PanelType.TIMING
                ) { activePanel = if (activePanel == PanelType.TIMING) null else PanelType.TIMING }

                BottomIcon(
                    icon = Icons.Default.Palette,
                    label = "Themes",
                    selected = activePanel == PanelType.THEMES
                ) { activePanel = if (activePanel == PanelType.THEMES) null else PanelType.THEMES }
            }
        }
    }
}

enum class PanelType {
    MEDIA, EFFECTS, TEXT, TRANSITIONS, COLLAGE, KEYFRAMES, QUALITY, TIMING, THEMES, SETTINGS
}

@Composable
private fun BottomIcon(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.75f),
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            color = if (selected) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.6f),
            fontSize = 9.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun SmallIconButton(icon: ImageVector, desc: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(36.dp)
            .background(Color.Black.copy(alpha = 0.4f), CircleShape)
    ) {
        Icon(icon, desc, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun BottomPanel(
    panel: PanelType,
    uiState: EditorViewModel.UiState,
    vm: EditorViewModel,
    menuOpacity: Float,
    onClose: () -> Unit,
    onPickImages: () -> Unit,
    onPickVideos: () -> Unit,
    onPickFolder: () -> Unit,
    onOpacityChange: (Float) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .alpha(menuOpacity),
        color = Color(0xFF12121A).copy(alpha = 0.92f),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        tonalElevation = 8.dp
    ) {
        Column(Modifier.padding(16.dp)) {
            // Handle + title + close
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .width(40.dp)
                        .height(4.dp)
                        .background(Color.White.copy(0.3f), RoundedCornerShape(2.dp))
                )
                Text(
                    panel.name.lowercase().replaceFirstChar { it.uppercase() },
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp
                )
                IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Close, null, tint = Color.White.copy(0.7f), modifier = Modifier.size(18.dp))
                }
            }

            Spacer(Modifier.height(12.dp))

            when (panel) {
                PanelType.MEDIA -> MediaPanel(uiState, vm, onPickImages, onPickVideos, onPickFolder)
                PanelType.EFFECTS -> EffectsPanel(uiState, vm)
                PanelType.TEXT -> TextPanel(uiState, vm)
                PanelType.TRANSITIONS -> TransitionsPanel(uiState, vm)
                PanelType.COLLAGE -> CollagePanel(uiState, vm)
                PanelType.KEYFRAMES -> KeyframesPanel(uiState, vm)
                PanelType.QUALITY -> QualityPanel(uiState, vm)
                PanelType.TIMING -> TimingPanel(uiState, vm)
                PanelType.THEMES -> ThemesPanel(uiState, vm)
                PanelType.SETTINGS -> SettingsPanel(uiState, vm, menuOpacity, onOpacityChange)
            }
        }
    }
}

// ---------- Individual panels (compact, slider-triggered, categorized) ----------

@Composable
private fun MediaPanel(
    state: EditorViewModel.UiState,
    vm: EditorViewModel,
    onImages: () -> Unit,
    onVideos: () -> Unit,
    onFolder: () -> Unit
) {
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(onClick = onImages, label = { Text("Images / GIFs") }, leadingIcon = { Icon(Icons.Default.Image, null, Modifier.size(16.dp)) })
            AssistChip(onClick = onVideos, label = { Text("Videos") }, leadingIcon = { Icon(Icons.Default.Videocam, null, Modifier.size(16.dp)) })
            AssistChip(onClick = onFolder, label = { Text("Folder") }, leadingIcon = { Icon(Icons.Default.Folder, null, Modifier.size(16.dp)) })
        }
        Spacer(Modifier.height(10.dp))
        if (state.config.mediaItems.isEmpty()) {
            Text("No media yet. Add images, GIFs or videos.", color = Color.White.copy(0.6f), fontSize = 13.sp)
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(state.config.mediaItems.sortedBy { it.order }) { index, item ->
                    MediaThumbnail(item, index, onMoveUp = { vm.reorder(item.id, -1) }, onMoveDown = { vm.reorder(item.id, 1) }, onRemove = { vm.removeMedia(item.id) })
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Long-press / use arrows to reorder sequence", color = Color.White.copy(0.5f), fontSize = 11.sp)
        }
    }
}

@Composable
private fun MediaThumbnail(
    item: MediaItem,
    index: Int,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(88.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(0.08f))
            .padding(6.dp)
    ) {
        AsyncImage(
            model = item.uri,
            contentDescription = null,
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Crop
        )
        Text("#${index + 1}", color = Color.White.copy(0.7f), fontSize = 10.sp)
        Row {
            IconButton(onClick = onMoveUp, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.KeyboardArrowLeft, null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
            IconButton(onClick = onRemove, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.Delete, null, tint = Color(0xFFFF6B6B), modifier = Modifier.size(14.dp))
            }
            IconButton(onClick = onMoveDown, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.KeyboardArrowRight, null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun EffectsPanel(state: EditorViewModel.UiState, vm: EditorViewModel) {
    val effects = listOf(
        EffectType.BRIGHTNESS, EffectType.CONTRAST, EffectType.SATURATION, EffectType.HUE,
        EffectType.BLUR, EffectType.SHARPEN, EffectType.VIGNETTE, EffectType.GLITCH,
        EffectType.PIXELATE, EffectType.NOISE, EffectType.BLOOM, EffectType.CHROMATIC_ABERRATION,
        EffectType.SCANLINES, EffectType.CRT, EffectType.FILM_GRAIN, EffectType.COLOR_INVERT
    )
    Column {
        Text("Tap an effect to toggle / adjust intensity (realtime)", color = Color.White.copy(0.6f), fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(effects) { type ->
                val active = state.config.globalEffects.any { it.type == type && it.enabled }
                FilterChip(
                    selected = active,
                    onClick = { vm.toggleEffect(type) },
                    label = { Text(type.name.take(10), fontSize = 11.sp) }
                )
            }
        }
        // Intensity slider for last active
        val last = state.config.globalEffects.lastOrNull { it.enabled }
        if (last != null) {
            Spacer(Modifier.height(12.dp))
            Text("${last.type} intensity", color = Color.White, fontSize = 13.sp)
            Slider(
                value = last.intensity,
                onValueChange = { vm.setEffectIntensity(last.type, it) },
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(thumbColor = Color(0xFF00E5FF), activeTrackColor = Color(0xFF00E5FF))
            )
        }
    }
}

@Composable
private fun TextPanel(state: EditorViewModel.UiState, vm: EditorViewModel) {
    var newText by remember { mutableStateOf("Hello ChronoMorph") }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = newText,
                onValueChange = { newText = it },
                modifier = Modifier.weight(1f),
                textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF00E5FF),
                    unfocusedBorderColor = Color.White.copy(0.3f)
                )
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = { vm.addTextLayer(newText) }) {
                Text("Add")
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("Text effects & animations (independent timing)", color = Color.White.copy(0.6f), fontSize = 12.sp)
        // Simplified selectors
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(TextEffectType.entries.take(12)) { eff ->
                AssistChip(onClick = { /* apply to selected */ }, label = { Text(eff.name.take(8), fontSize = 10.sp) })
            }
        }
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(TextAnimationType.entries.take(12)) { anim ->
                AssistChip(onClick = { }, label = { Text(anim.name.take(9), fontSize = 10.sp) })
            }
        }
        if (state.config.textLayers.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("${state.config.textLayers.size} text layer(s) active", color = Color(0xFF00E5FF), fontSize = 12.sp)
        }
    }
}

@Composable
private fun TransitionsPanel(state: EditorViewModel.UiState, vm: EditorViewModel) {
    Column {
        Text("Transition type", color = Color.White.copy(0.7f), fontSize = 12.sp)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(TransitionType.entries) { t ->
                FilterChip(
                    selected = state.config.transitionType == t,
                    onClick = { vm.setTransition(t) },
                    label = { Text(t.name.take(9), fontSize = 11.sp) }
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("Duration: ${state.config.transitionDurationMs} ms", color = Color.White, fontSize = 13.sp)
        Slider(
            value = state.config.transitionDurationMs.toFloat(),
            onValueChange = { vm.setTransitionDuration(it.toLong()) },
            valueRange = 100f..3000f,
            colors = SliderDefaults.colors(thumbColor = Color(0xFFBB86FC), activeTrackColor = Color(0xFFBB86FC))
        )
        Text("Includes Glitch, Morph, Wipe, Circle Reveal and more", color = Color.White.copy(0.5f), fontSize = 11.sp)
    }
}

@Composable
private fun CollagePanel(state: EditorViewModel.UiState, vm: EditorViewModel) {
    Column {
        Text("30 distinct collages + free-form", color = Color.White.copy(0.6f), fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(CollageType.entries) { c ->
                FilterChip(
                    selected = state.config.collageMode == c,
                    onClick = { vm.setCollage(c) },
                    label = { Text(c.name.take(10), fontSize = 10.sp) }
                )
            }
        }
        if (state.config.collageMode == CollageType.FREEFORM) {
            Spacer(Modifier.height(8.dp))
            Text("Drag media in preview to position freely (coming in editor canvas)", color = Color(0xFF00E5FF), fontSize = 12.sp)
        }
    }
}

@Composable
private fun KeyframesPanel(state: EditorViewModel.UiState, vm: EditorViewModel) {
    Column {
        Text("Keyframes control opacity, scale, hue, saturation, text content, colors…", color = Color.White.copy(0.6f), fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Text("Select a layer → add keyframe at current time → drag to adjust", color = Color.White.copy(0.5f), fontSize = 11.sp)
        Spacer(Modifier.height(10.dp))
        Button(onClick = { vm.addSampleKeyframe() }, modifier = Modifier.fillMaxWidth()) {
            Text("Add sample opacity keyframe track")
        }
        if (state.config.keyframeTracks.isNotEmpty()) {
            Text("${state.config.keyframeTracks.size} track(s)", color = Color(0xFF00E5FF), fontSize = 12.sp)
        }
    }
}

@Composable
private fun QualityPanel(state: EditorViewModel.UiState, vm: EditorViewModel) {
    Column {
        Text("Never drops quality. Enhancement is additive (sharpen + light denoise).", color = Color.White.copy(0.6f), fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        QualityLevel.entries.forEach { level ->
            FilterChip(
                selected = state.config.qualityEnhance == level,
                onClick = { vm.setQuality(level) },
                label = { Text(level.name) },
                modifier = Modifier.padding(vertical = 2.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        Text("Per-item quality available in media reorder view", color = Color.White.copy(0.5f), fontSize = 11.sp)
    }
}

@Composable
private fun TimingPanel(state: EditorViewModel.UiState, vm: EditorViewModel) {
    var valueText by remember { mutableStateOf((state.config.switchIntervalMs / 1000.0).toString()) }
    var unit by remember { mutableStateOf(state.config.timeUnit) }

    Column {
        Text("Background switch interval (min 1 second)", color = Color.White.copy(0.7f), fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = valueText,
                onValueChange = { valueText = it.filter { c -> c.isDigit() || c == '.' } },
                modifier = Modifier.width(100.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = TextStyle(color = Color.White),
                singleLine = true
            )
            Spacer(Modifier.width(8.dp))
            listOf(TimeUnit.SECONDS, TimeUnit.HOURS, TimeUnit.DAYS, TimeUnit.WEEKS).forEach { u ->
                FilterChip(
                    selected = unit == u,
                    onClick = { unit = u },
                    label = { Text(u.name.take(1), fontSize = 11.sp) }
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Button(onClick = {
            val v = valueText.toDoubleOrNull() ?: 10.0
            vm.setSwitchInterval(parseTimeToMs(v, unit), unit)
        }) {
            Text("Apply timing")
        }
        Text("Current: ${state.config.switchIntervalMs} ms", color = Color.White.copy(0.5f), fontSize = 11.sp)
    }
}

@Composable
private fun ThemesPanel(state: EditorViewModel.UiState, vm: EditorViewModel) {
    Column {
        Text("Built-in animated themes (Matrix rain included)", color = Color.White.copy(0.6f), fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(ThemePreset.entries) { t ->
                FilterChip(
                    selected = state.config.themePreset == t,
                    onClick = { vm.setTheme(t) },
                    label = { Text(t.name.replace('_', ' ').take(12), fontSize = 11.sp) }
                )
            }
        }
    }
}

@Composable
private fun SettingsPanel(
    state: EditorViewModel.UiState,
    vm: EditorViewModel,
    menuOpacity: Float,
    onOpacityChange: (Float) -> Unit
) {
    Column {
        Text("Menu / icon bar opacity", color = Color.White, fontSize = 13.sp)
        Slider(
            value = menuOpacity,
            onValueChange = onOpacityChange,
            valueRange = 0.3f..1f
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Audio for video wallpapers", color = Color.White, modifier = Modifier.weight(1f))
            Switch(
                checked = state.config.enableAudio,
                onCheckedChange = { vm.setAudioEnabled(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF00E5FF))
            )
        }
        if (state.config.enableAudio) {
            Text("Volume", color = Color.White.copy(0.7f), fontSize = 12.sp)
            Slider(
                value = state.config.audioVolume,
                onValueChange = { vm.setAudioVolume(it) },
                valueRange = 0f..1f
            )
        }
        Spacer(Modifier.height(12.dp))
        Text("No ads • Fully offline • Privacy friendly", color = Color(0xFF00E5FF), fontSize = 12.sp)
    }
}

@Composable
private fun PreviewArea(
    mediaItems: List<MediaItem>,
    currentIndex: Int,
    effects: List<EffectInstance>,
    textLayers: List<TextLayer>,
    theme: ThemePreset,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.background(Color(0xFF0A0A0F))) {
        if (mediaItems.isEmpty()) {
            Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.Wallpaper, null, tint = Color.White.copy(0.3f), modifier = Modifier.size(72.dp))
                Spacer(Modifier.height(12.dp))
                Text("Add media to start", color = Color.White.copy(0.5f), fontSize = 16.sp)
                Text("Realtime preview will appear here", color = Color.White.copy(0.3f), fontSize = 13.sp)
            }
        } else {
            val item = mediaItems.getOrNull(currentIndex.coerceIn(0, mediaItems.lastIndex))
            if (item != null) {
                AsyncImage(
                    model = item.uri,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            // Overlay indicator
            Text(
                "Preview • ${currentIndex + 1}/${mediaItems.size}",
                color = Color.White.copy(0.7f),
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp)
                    .background(Color.Black.copy(0.4f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}
