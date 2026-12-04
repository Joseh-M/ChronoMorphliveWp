package com.chronomorph.livewp.ui

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.Gradient
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapCalls
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chronomorph.livewp.engine.Catalogs
import com.chronomorph.livewp.engine.ChronoLiveCanvas
import com.chronomorph.livewp.engine.WallpaperRepository
import com.chronomorph.livewp.model.AnimatedTextLayer
import com.chronomorph.livewp.model.DefaultThemePreset
import com.chronomorph.livewp.model.KeyframeNode
import com.chronomorph.livewp.model.MediaItem
import com.chronomorph.livewp.model.MediaKind
import com.chronomorph.livewp.model.PlaybackEffect
import com.chronomorph.livewp.model.TimeUnitOption
import com.chronomorph.livewp.model.TransitionEffect
import com.chronomorph.livewp.service.ChronoWallpaperService
import kotlinx.coroutines.launch

private enum class DockCategory(val label: String, val icon: ImageVector) {
    COLLAGE("Collage", Icons.Default.Dashboard),
    CROP_LOOP("Crop & Loop", Icons.Default.Crop),
    SEQUENCE("Sequence", Icons.Default.SwapCalls),
    TIMER("Timer", Icons.Default.Schedule),
    TRANSITION("Transition", Icons.Default.Animation),
    EFFECTS("Effects", Icons.Default.AutoAwesome),
    TEXT_KF("Text & KF", Icons.Default.TextFields),
    MASK("Mask", Icons.Default.Gradient),
    AUDIO("Audio", Icons.Default.QueueMusic),
    THEMES("Themes", Icons.Default.Palette),
    SETTINGS("Settings", Icons.Default.Settings)
}

@Composable
fun ChronoMainScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val config by WallpaperRepository.configFlow.collectAsState()

    var activeCategory by remember { mutableStateOf<DockCategory?>(null) }
    var selectedElementIdx by remember { mutableIntStateOf(0) }
    var activeSliderKey by remember { mutableStateOf<String?>(null) }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            val newItems = uris.map { uri ->
                val mime = context.contentResolver.getType(uri) ?: ""
                val kind = when {
                    mime.startsWith("video/") -> MediaKind.VIDEO
                    mime.contains("gif") -> MediaKind.GIF
                    else -> MediaKind.IMAGE
                }
                MediaItem(
                    uriString = uri.toString(),
                    displayName = uri.lastPathSegment ?: "Media",
                    kind = kind,
                    enhanceQuality = config.enhanceAllQuality
                )
            }
            WallpaperRepository.updateInMemory { cur ->
                val list = cur.elements.toMutableList()
                val targetIdx = selectedElementIdx.coerceIn(0, (list.size - 1).coerceAtLeast(0))
                if (list.isNotEmpty()) {
                    list[targetIdx] = list[targetIdx].copy(
                        mediaSequence = list[targetIdx].mediaSequence + newItems
                    )
                }
                cur.copy(elements = list)
            }
            scope.launch { WallpaperRepository.saveConfig(context, WallpaperRepository.configFlow.value) }
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            WallpaperRepository.updateInMemory { cur ->
                cur.copy(folderUriStrings = (cur.folderUriStrings + treeUri.toString()).distinct())
            }
            scope.launch { WallpaperRepository.saveConfig(context, WallpaperRepository.configFlow.value) }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF070A12))) {
        ChronoLiveCanvas(
            config = config,
            modifier = Modifier.fillMaxSize()
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ChronoMorphliveWp",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White.copy(alpha = 0.9f),
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0E1422).copy(alpha = 0.65f))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )

            Button(
                onClick = {
                    scope.launch { WallpaperRepository.saveConfig(context, config) }
                    val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                        putExtra(
                            WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                            ComponentName(context, ChronoWallpaperService::class.java)
                        )
                    }
                    context.startActivity(intent)
                },
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Wallpaper, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Set Wallpaper")
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
        ) {
            AnimatedVisibility(
                visible = activeCategory != null,
                enter = slideInVertically(initialOffsetY = { it }),
                exit = slideOutVertically(targetOffsetY = { it })
            ) {
                val cat = activeCategory
                if (cat != null) {
                    CollapsibleBottomSheet70(
                        category = cat,
                        activeSliderKey = activeSliderKey,
                        onToggleSlider = { key ->
                            activeSliderKey = if (activeSliderKey == key) null else key
                        },
                        selectedElementIdx = selectedElementIdx,
                        onSelectElementIdx = { selectedElementIdx = it },
                        onPickMedia = { mediaPicker.launch(arrayOf("image/*", "video/*")) },
                        onPickFolder = { folderPicker.launch(null) },
                        onClose = {
                            activeCategory = null
                            activeSliderKey = null
                        },
                        onSave = {
                            scope.launch { WallpaperRepository.saveConfig(context, WallpaperRepository.configFlow.value) }
                        }
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF070A12).copy(alpha = 0.55f))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockCategory.entries.forEach { item ->
                    val selected = activeCategory == item
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .alpha(config.menuIconAlpha)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) Color(0xFF38BDF8).copy(alpha = 0.28f)
                                else Color(0xFF1B2438).copy(alpha = 0.65f)
                            )
                            .clickable {
                                activeCategory = if (selected) null else item
                                activeSliderKey = null
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}
@Composable
private fun CollapsibleBottomSheet70(
    category: DockCategory,
    activeSliderKey: String?,
    onToggleSlider: (String) -> Unit,
    selectedElementIdx: Int,
    onSelectElementIdx: (Int) -> Unit,
    onPickMedia: () -> Unit,
    onPickFolder: () -> Unit,
    onClose: () -> Unit,
    onSave: () -> Unit
) {
    val config by WallpaperRepository.configFlow.collectAsState()
    val safeIdx = selectedElementIdx.coerceIn(0, (config.elements.size - 1).coerceAtLeast(0))
    val currentElement = config.elements.getOrNull(safeIdx)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(340.dp)
            .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
            .background(Color(0xFF0E1422).copy(alpha = 0.70f))
            .padding(14.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = category.label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
            }
        }

        if (config.elements.size > 1) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                config.elements.forEachIndexed { idx, _ ->
                    FilterChip(
                        selected = idx == safeIdx,
                        onClick = { onSelectElementIdx(idx) },
                        label = { Text("Item ${idx + 1}") }
                    )
                }
            }
        }

        when (category) {
            DockCategory.COLLAGE -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onPickMedia) { Text("+ Media") }
                    OutlinedButton(onClick = onPickFolder) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("+ Folder (${config.folderUriStrings.size})")
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Catalogs.collagePresets.forEach { preset ->
                        FilterChip(
                            selected = config.collageId == preset.id,
                            onClick = {
                                WallpaperRepository.applyCollagePreset(preset.id)
                                onSave()
                            },
                            label = { Text("${preset.id}. ${preset.name}") }
                        )
                    }
                }
                if (config.collageId == 30 && currentElement != null) {
                    SmallSliderTrigger("Move X", activeSliderKey == "ff_x", { onToggleSlider("ff_x") })
                    if (activeSliderKey == "ff_x") {
                        Slider(
                            value = currentElement.offsetX,
                            onValueChange = { v ->
                                updateElement(safeIdx) { it.copy(offsetX = v.coerceIn(0f, 0.85f)) }
                            }
                        )
                    }
                    SmallSliderTrigger("Move Y", activeSliderKey == "ff_y", { onToggleSlider("ff_y") })
                    if (activeSliderKey == "ff_y") {
                        Slider(
                            value = currentElement.offsetY,
                            onValueChange = { v ->
                                updateElement(safeIdx) { it.copy(offsetY = v.coerceIn(0f, 0.85f)) }
                            }
                        )
                    }
                    SmallSliderTrigger("Resize", activeSliderKey == "ff_sz", { onToggleSlider("ff_sz") })
                    if (activeSliderKey == "ff_sz") {
                        Slider(
                            value = currentElement.widthFraction,
                            valueRange = 0.15f..1f,
                            onValueChange = { v ->
                                updateElement(safeIdx) { it.copy(widthFraction = v, heightFraction = v) }
                            }
                        )
                    }
                }
            }

            DockCategory.CROP_LOOP -> {
                if (currentElement != null) {
                    SmallSliderTrigger("Crop Right Edge", activeSliderKey == "crop_r", { onToggleSlider("crop_r") })
                    if (activeSliderKey == "crop_r") {
                        Slider(
                            value = currentElement.effectiveCropRight(),
                            valueRange = 0.1f..1f,
                            onValueChange = { v ->
                                updateElement(safeIdx) { it.copy(cropRight = v) }
                            }
                        )
                    }
                    SmallSliderTrigger("Crop Bottom Edge", activeSliderKey == "crop_b", { onToggleSlider("crop_b") })
                    if (activeSliderKey == "crop_b") {
                        Slider(
                            value = currentElement.effectiveCropBottom(),
                            valueRange = 0.1f..1f,
                            onValueChange = { v ->
                                updateElement(safeIdx) { it.copy(cropBottom = v) }
                            }
                        )
                    }
                    SmallSliderTrigger(
                        label = "Independent Loop (${currentElement.independentLoopSec.toInt()}s)",
                        expanded = activeSliderKey == "loop_sec",
                        onClick = { onToggleSlider("loop_sec") }
                    )
                    if (activeSliderKey == "loop_sec") {
                        Slider(
                            value = currentElement.independentLoopSec,
                            valueRange = 1f..30f,
                            onValueChange = { v ->
                                updateElement(safeIdx) { it.copy(independentLoopSec = v) }
                            }
                        )
                    }
                    SmallSliderTrigger("Saturation", activeSliderKey == "sat", { onToggleSlider("sat") })
                    if (activeSliderKey == "sat") {
                        Slider(
                            value = currentElement.saturation,
                            valueRange = 0f..2f,
                            onValueChange = { v ->
                                updateElement(safeIdx) { it.copy(saturation = v) }
                            }
                        )
                    }
                }
            }

            DockCategory.SEQUENCE -> {
                val seq = currentElement?.mediaSequence.orEmpty()
                if (seq.isEmpty()) {
                    Text("No files in this item yet. Add media from Collage.", color = Color.White.copy(alpha = 0.75f))
                } else {
                    seq.forEachIndexed { mIdx, media ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${mIdx + 1}. ${media.displayName} (${media.kind.name})",
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            Row {
                                IconButton(
                                    onClick = { if (mIdx > 0) WallpaperRepository.moveSequenceItem(safeIdx, mIdx, mIdx - 1) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move Up", tint = Color.White)
                                }
                                IconButton(
                                    onClick = {
                                        if (mIdx < seq.lastIndex) WallpaperRepository.moveSequenceItem(safeIdx, mIdx, mIdx + 1)
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move Down", tint = Color.White)
                                }
                            }
                        }
                    }
                }
            }

            DockCategory.TIMER -> {
                var rawInput by remember(config.switchIntervalValue) {
                    mutableStateOf(config.switchIntervalValue.coerceAtLeast(1L).toString())
                }
                OutlinedTextField(
                    value = rawInput,
                    onValueChange = { txt ->
                        rawInput = txt
                        val parsed = txt.toLongOrNull()?.coerceAtLeast(1L)
                        if (parsed != null) {
                            WallpaperRepository.updateInMemory { it.copy(switchIntervalValue = parsed) }
                        }
                    },
                    label = { Text("Switch Value (min 1)") },
                    singleLine = true
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TimeUnitOption.entries.forEach { unit ->
                        FilterChip(
                            selected = config.switchIntervalUnit == unit,
                            onClick = {
                                WallpaperRepository.updateInMemory { it.copy(switchIntervalUnit = unit) }
                                onSave()
                            },
                            label = { Text(unit.label) }
                        )
                    }
                }
            }

            DockCategory.TRANSITION -> {
                SmallSliderTrigger(
                    label = "Transition Duration (${String.format("%.1f", config.transitionDurationSec)}s)",
                    expanded = activeSliderKey == "trans_dur",
                    onClick = { onToggleSlider("trans_dur") }
                )
                if (activeSliderKey == "trans_dur") {
                    Slider(
                        value = config.transitionDurationSec,
                        valueRange = 0.1f..4.0f,
                        onValueChange = { v ->
                            WallpaperRepository.updateInMemory { it.copy(transitionDurationSec = v) }
                        }
                    )
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TransitionEffect.entries.forEach { tr ->
                        FilterChip(
                            selected = config.transitionEffect == tr,
                            onClick = {
                                WallpaperRepository.updateInMemory { it.copy(transitionEffect = tr) }
                                onSave()
                            },
                            label = { Text(tr.displayName) }
                        )
                    }
                }
            }
            DockCategory.EFFECTS -> {
                SmallSliderTrigger("Effect Intensity", activeSliderKey == "pb_int", { onToggleSlider("pb_int") })
                if (activeSliderKey == "pb_int") {
                    Slider(
                        value = config.playbackEffectIntensity,
                        onValueChange = { v ->
                            WallpaperRepository.updateInMemory { it.copy(playbackEffectIntensity = v) }
                        }
                    )
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PlaybackEffect.entries.forEach { pb ->
                        FilterChip(
                            selected = config.playbackEffect == pb,
                            onClick = {
                                WallpaperRepository.updateInMemory { it.copy(playbackEffect = pb) }
                                onSave()
                            },
                            label = { Text(pb.displayName) }
                        )
                    }
                }
            }

            DockCategory.TEXT_KF -> {
                val activeLayer = config.textLayers.firstOrNull()
                if (activeLayer == null) {
                    Button(onClick = {
                        WallpaperRepository.updateInMemory { cur ->
                            cur.copy(
                                textLayers = listOf(
                                    AnimatedTextLayer(
                                        baseText = "ChronoMorph",
                                        keyframes = listOf(
                                            KeyframeNode(0f, "ChronoMorph", 0.5f, 0.35f),
                                            KeyframeNode(2.5f, "Keyframe Shift", 0.5f, 0.65f, color = Color(0xFF38BDF8))
                                        )
                                    )
                                )
                            )
                        }
                    }) {
                        Text("+ Add Animated Keyframe Text")
                    }
                } else {
                    OutlinedTextField(
                        value = activeLayer.baseText,
                        onValueChange = { newText ->
                            WallpaperRepository.updateInMemory { cur ->
                                val updated = cur.textLayers.mapIndexed { idx, l ->
                                    if (idx == 0) l.copy(baseText = newText) else l
                                }
                                cur.copy(textLayers = updated)
                            }
                        },
                        label = { Text("Text Content") },
                        singleLine = true
                    )
                    Text(
                        text = "Effect: ${Catalogs.textEffects[activeLayer.textEffectIndex]} | Anim: ${Catalogs.textAnimations[activeLayer.textAnimationIndex]}",
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            WallpaperRepository.updateInMemory { cur ->
                                val updated = cur.textLayers.mapIndexed { idx, l ->
                                    if (idx == 0) {
                                        l.copy(textEffectIndex = (l.textEffectIndex + 1) % Catalogs.textEffects.size)
                                    } else l
                                }
                                cur.copy(textLayers = updated)
                            }
                        }) { Text("Next Text Effect (30)") }

                        OutlinedButton(onClick = {
                            WallpaperRepository.updateInMemory { cur ->
                                val updated = cur.textLayers.mapIndexed { idx, l ->
                                    if (idx == 0) {
                                        l.copy(textAnimationIndex = (l.textAnimationIndex + 1) % Catalogs.textAnimations.size)
                                    } else l
                                }
                                cur.copy(textLayers = updated)
                            }
                        }) { Text("Next Text Anim (50)") }
                    }
                    OutlinedButton(onClick = {
                        WallpaperRepository.updateInMemory { cur ->
                            val updated = cur.textLayers.mapIndexed { idx, l ->
                                if (idx == 0) {
                                    val nextT = (l.keyframes.maxOfOrNull { it.timeSec } ?: 0f) + 1.5f
                                    val nextY = if (l.keyframes.size % 2 == 0) 0.30f else 0.72f
                                    l.copy(
                                        keyframes = l.keyframes + KeyframeNode(
                                            timeSec = nextT,
                                            textOverride = "${l.baseText} #${l.keyframes.size + 1}",
                                            posYFraction = nextY,
                                            color = Color(0xFFA855F7)
                                        )
                                    )
                                } else l
                            }
                            cur.copy(textLayers = updated)
                        }
                    }) {
                        Icon(Icons.Default.Timeline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("+ Keyframe (${activeLayer.keyframes.size})")
                    }
                }
            }

            DockCategory.MASK -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Gradient Mask", color = Color.White)
                    Switch(
                        checked = config.gradientMask.enabled,
                        onCheckedChange = { enabled ->
                            WallpaperRepository.updateInMemory {
                                it.copy(gradientMask = it.gradientMask.copy(enabled = enabled))
                            }
                        }
                    )
                }
                if (config.gradientMask.enabled) {
                    SmallSliderTrigger("Mask Angle", activeSliderKey == "mask_ang", { onToggleSlider("mask_ang") })
                    if (activeSliderKey == "mask_ang") {
                        Slider(
                            value = config.gradientMask.angleDeg,
                            valueRange = 0f..360f,
                            onValueChange = { deg ->
                                WallpaperRepository.updateInMemory {
                                    it.copy(gradientMask = it.gradientMask.copy(angleDeg = deg))
                                }
                            }
                        )
                    }
                }
            }

            DockCategory.AUDIO -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Background Audio (Off = Silent)", color = Color.White)
                    Switch(
                        checked = config.audioEnabled,
                        onCheckedChange = { enabled ->
                            WallpaperRepository.updateInMemory { it.copy(audioEnabled = enabled) }
                        }
                    )
                }
                if (config.audioEnabled) {
                    SmallSliderTrigger("Audio Volume", activeSliderKey == "aud_vol", { onToggleSlider("aud_vol") })
                    if (activeSliderKey == "aud_vol") {
                        Slider(
                            value = config.audioVolume,
                            onValueChange = { v ->
                                WallpaperRepository.updateInMemory { it.copy(audioVolume = v) }
                            }
                        )
                    }
                }
            }

            DockCategory.THEMES -> {
                DefaultThemePreset.entries.forEach { preset ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable {
                                WallpaperRepository.applyDefaultTheme(preset)
                                onSave()
                            }
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(preset.displayName, fontWeight = FontWeight.Bold, color = Color.White)
                            Text(preset.description, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f))
                        }
                        Icon(Icons.Default.FormatColorFill, contentDescription = null, tint = Color(0xFF38BDF8))
                    }
                }
            }

            DockCategory.SETTINGS -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.HighQuality, contentDescription = null, tint = Color(0xFF10B981))
                        Spacer(Modifier.width(6.dp))
                        Text("Quality Enhancement (No Downscale)", color = Color.White)
                    }
                    Switch(
                        checked = config.enhanceAllQuality,
                        onCheckedChange = { en ->
                            WallpaperRepository.updateInMemory { it.copy(enhanceAllQuality = en) }
                        }
                    )
                }
                SmallSliderTrigger(
                    label = "Menu Icon Transparency (${(config.menuIconAlpha * 100).toInt()}%)",
                    expanded = activeSliderKey == "icon_alpha",
                    onClick = { onToggleSlider("icon_alpha") }
                )
                if (activeSliderKey == "icon_alpha") {
                    Slider(
                        value = config.menuIconAlpha,
                        valueRange = 0.15f..1.0f,
                        onValueChange = { a ->
                            WallpaperRepository.updateInMemory { it.copy(menuIconAlpha = a) }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SmallSliderTrigger(
    label: String,
    expanded: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.10f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White
        )
        Spacer(Modifier.width(6.dp))
        Icon(
            imageVector = Icons.Default.ExpandLess,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(16.dp)
        )
    }
}

private fun updateElement(index: Int, transform: (com.chronomorph.livewp.model.CollageElement) -> com.chronomorph.livewp.model.CollageElement) {
    WallpaperRepository.updateInMemory { cur ->
        val list = cur.elements.toMutableList()
        if (index in list.indices) {
            list[index] = transform(list[index])
        }
        cur.copy(elements = list)
    }
}
