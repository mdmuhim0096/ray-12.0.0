package com.example.feature.editor

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Rotate90DegreesCw
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.model.AspectRatioPreset
import com.example.core.util.TimeFormatter
import com.example.domain.model.CanvasBackgroundMode
import com.example.domain.model.CanvasFitMode
import com.example.domain.model.CanvasSettings
import com.example.domain.model.CropRectData
import com.example.domain.model.ImageOverlayItem
import com.example.domain.model.KeyframeEasing
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.LayerAnimationSettings
import com.example.domain.model.StickerOverlayItem
import com.example.domain.model.TimelineRangeGuards
import com.example.domain.model.VideoClipItem
import com.example.domain.model.VoiceEffectType
import java.util.Locale

enum class EditSubMode(val label: String) {
    QUICK("Actions"),
    ANIMATION("Animate"),
    TRIM("Trim"),
    SPEED("Speed"),
    TRANSFORM("Transform"),
    AUDIO("Volume / Voice"),
    CHROMA("Chroma Key"),
    KEYFRAMES("Keyframes")
}

@Composable
fun EditPanel(
    selectedClip: VideoClipItem?,
    playheadMillis: Long,
    isProcessingClip: Boolean,
    onSplit: () -> Unit,
    onTrim: (Long, Long) -> Unit,
    onMergeNext: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onMoveClip: (Int) -> Unit,
    onSetSpeed: (Float) -> Unit,
    onToggleReverse: () -> Unit,
    onFreezeFrame: () -> Unit,
    onRotate90: () -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit,
    onSetCrop: (CropRectData) -> Unit,
    onSetTransform: (Float, Float, Float, Float) -> Unit,
    onToggleMute: () -> Unit,
    onSetVolume: (Float) -> Unit,
    onSetVoiceEffect: (VoiceEffectType) -> Unit,
    onUpdateChromaKey: (Boolean, Long, Float, Float) -> Unit,
    isChromaPickerActive: Boolean = false,
    onToggleChromaPicker: () -> Unit = {},
    onUpdateAnimation: ((LayerAnimationSettings) -> LayerAnimationSettings) -> Unit = {},
    onPreviewAnimation: (String) -> Unit = {},
    onAddKeyframe: (KeyframeProperty, Float, KeyframeEasing) -> Unit,
    onDeleteKeyframe: (String) -> Unit,
    onOpenSubModePopup: ((EditSubMode) -> Unit)? = null
) {
    if (selectedClip == null) {
        Text(
            text = "Import or select a video/photo clip to edit.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(12.dp)
        )
        return
    }

    var subMode by remember { mutableStateOf(EditSubMode.QUICK) }
    var showCropDialog by remember { mutableStateOf(false) }

    if (showCropDialog) {
        var left by remember(selectedClip.id) { mutableStateOf(selectedClip.cropRect.left) }
        var top by remember(selectedClip.id) { mutableStateOf(selectedClip.cropRect.top) }
        var right by remember(selectedClip.id) { mutableStateOf(selectedClip.cropRect.right) }
        var bottom by remember(selectedClip.id) { mutableStateOf(selectedClip.cropRect.bottom) }

        AlertDialog(
            onDismissRequest = { showCropDialog = false },
            title = { Text("Crop Video Frame") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Left ${(left * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(value = left.coerceIn(0f, 0.8f), onValueChange = { left = it.coerceAtMost(right - 0.15f) }, valueRange = 0f..0.8f)
                    Text("Right ${(right * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(value = right.coerceIn(0.2f, 1f), onValueChange = { right = it.coerceAtLeast(left + 0.15f) }, valueRange = 0.2f..1f)
                    Text("Top ${(top * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(value = top.coerceIn(0f, 0.8f), onValueChange = { top = it.coerceAtMost(bottom - 0.15f) }, valueRange = 0f..0.8f)
                    Text("Bottom ${(bottom * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(value = bottom.coerceIn(0.2f, 1f), onValueChange = { bottom = it.coerceAtLeast(top + 0.15f) }, valueRange = 0.2f..1f)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSetCrop(CropRectData(left, top, right, bottom))
                    showCropDialog = false
                }) { Text("Apply", maxLines = 1, softWrap = false) }
            },
            dismissButton = {
                TextButton(onClick = {
                    onSetCrop(CropRectData())
                    showCropDialog = false
                }) { Text("Reset", maxLines = 1, softWrap = false) }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(EditSubMode.entries) { mode ->
                    FilterChip(
                        selected = if (onOpenSubModePopup != null) mode == EditSubMode.QUICK else subMode == mode,
                        onClick = {
                            if (onOpenSubModePopup != null && mode != EditSubMode.QUICK) {
                                onOpenSubModePopup(mode)
                            } else {
                                subMode = mode
                            }
                        },
                        label = { Text(mode.label, maxLines = 1, softWrap = false) }
                    )
                }
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("delete_video_clip_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Delete selected clip",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }

        val effectiveMode = if (onOpenSubModePopup != null) EditSubMode.QUICK else subMode
        when (effectiveMode) {
            EditSubMode.QUICK -> {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilledTonalButton(onClick = onSplit, modifier = Modifier.testTag("edit_split_button")) {
                            Icon(Icons.Filled.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Split", maxLines = 1, softWrap = false)
                        }
                    }
                    item {
                        FilledTonalButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("edit_quick_delete_clip_button")
                        ) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Delete", color = MaterialTheme.colorScheme.error, maxLines = 1, softWrap = false)
                        }
                    }
                    item {
                        FilledTonalButton(
                            onClick = onToggleReverse,
                            enabled = !isProcessingClip,
                            modifier = Modifier.testTag("edit_reverse_clip_button")
                        ) {
                            Icon(Icons.Filled.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = when {
                                    isProcessingClip -> "Reversing..."
                                    selectedClip.isReversed -> "Reversed"
                                    else -> "Reverse"
                                },
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    item {
                        FilledTonalButton(onClick = onDuplicate) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Duplicate", maxLines = 1, softWrap = false)
                        }
                    }
                    item {
                        FilledTonalButton(onClick = onMergeNext) {
                            Icon(Icons.Filled.MergeType, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Merge Next", maxLines = 1, softWrap = false)
                        }
                    }
                    item {
                        FilledTonalButton(onClick = { showCropDialog = true }) {
                            Icon(Icons.Filled.Crop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Crop", maxLines = 1, softWrap = false)
                        }
                    }
                    item {
                        FilledTonalButton(onClick = onRotate90) {
                            Icon(Icons.Filled.Rotate90DegreesCw, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Rotate", maxLines = 1, softWrap = false)
                        }
                    }
                    item {
                        FilledTonalButton(onClick = onFlipH) {
                            Icon(Icons.Filled.Flip, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Flip H", maxLines = 1, softWrap = false)
                        }
                    }
                    item {
                        FilledTonalButton(onClick = onFlipV) {
                            Text("Flip V", maxLines = 1, softWrap = false)
                        }
                    }
                    item {
                        FilledTonalButton(onClick = onFreezeFrame) {
                            Icon(Icons.Filled.PauseCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Freeze", maxLines = 1, softWrap = false)
                        }
                    }
                    item {
                        IconButton(onClick = { onMoveClip(-1) }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Move clip left")
                        }
                    }
                    item {
                        IconButton(onClick = { onMoveClip(1) }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Move clip right")
                        }
                    }
                }
            }

            else -> {
                EditSubToolContent(
                    mode = effectiveMode,
                    selectedClip = selectedClip,
                    onTrim = onTrim,
                    onSetSpeed = onSetSpeed,
                    onSetTransform = onSetTransform,
                    onToggleMute = onToggleMute,
                    onSetVolume = onSetVolume,
                    onSetVoiceEffect = onSetVoiceEffect,
                    onUpdateChromaKey = onUpdateChromaKey,
                    isChromaPickerActive = isChromaPickerActive,
                    onToggleChromaPicker = onToggleChromaPicker,
                    onUpdateAnimation = onUpdateAnimation,
                    onPreviewAnimation = onPreviewAnimation,
                    onAddKeyframe = onAddKeyframe,
                    onDeleteKeyframe = onDeleteKeyframe
                )
            }
        }
    }
}

@Composable
fun EditSubToolContent(
    mode: EditSubMode,
    selectedClip: VideoClipItem,
    onTrim: (Long, Long) -> Unit,
    onSetSpeed: (Float) -> Unit,
    onSetTransform: (Float, Float, Float, Float) -> Unit,
    onToggleMute: () -> Unit,
    onSetVolume: (Float) -> Unit,
    onSetVoiceEffect: (VoiceEffectType) -> Unit,
    onUpdateChromaKey: (Boolean, Long, Float, Float) -> Unit,
    isChromaPickerActive: Boolean,
    onToggleChromaPicker: () -> Unit,
    onUpdateAnimation: ((LayerAnimationSettings) -> LayerAnimationSettings) -> Unit,
    onPreviewAnimation: (String) -> Unit,
    onAddKeyframe: (KeyframeProperty, Float, KeyframeEasing) -> Unit,
    onDeleteKeyframe: (String) -> Unit,
    onDismissPopup: (() -> Unit)? = null
) {
    when (mode) {
        EditSubMode.QUICK -> Unit

        EditSubMode.ANIMATION -> {
            LayerAnimationControlsPanel(
                settings = selectedClip.clipAnimation,
                maxDurationMs = selectedClip.effectiveDurationMs,
                onUpdate = { next -> onUpdateAnimation { next } },
                onPreviewPhase = onPreviewAnimation,
                useGrid = true,
                testTagPrefix = "video_anim"
            )
        }

        EditSubMode.TRIM -> {
            val trimBounds = TimelineRangeGuards.resolveTrimBounds(
                originalDurationMs = selectedClip.originalDurationMs,
                trimStartMs = selectedClip.trimStartMs,
                trimEndMs = selectedClip.trimEndMs
            )
            val startRangeMax = trimBounds.maxStartMs.toFloat().coerceAtLeast(100f)
            val endRangeMin = trimBounds.minEndMs.toFloat()
            val endRangeMax = trimBounds.maxDurationMs.toFloat().coerceAtLeast(endRangeMin + 100f)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "In ${TimeFormatter.formatDuration(trimBounds.startMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.width(68.dp)
                    )
                    Slider(
                        value = trimBounds.startMs.toFloat().coerceIn(0f, startRangeMax),
                        onValueChange = { s -> onTrim(s.toLong(), trimBounds.endMs) },
                        valueRange = 0f..startRangeMax,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Out ${TimeFormatter.formatDuration(trimBounds.endMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.width(68.dp)
                    )
                    Slider(
                        value = trimBounds.endMs.toFloat().coerceIn(endRangeMin, endRangeMax),
                        onValueChange = { e -> onTrim(trimBounds.startMs, e.toLong()) },
                        valueRange = endRangeMin..endRangeMax,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        EditSubMode.SPEED -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Filled.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = String.format(Locale.US, "%.2fx", selectedClip.speed),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false
                    )
                    Slider(
                        value = selectedClip.speed.coerceIn(0.25f, 4.0f),
                        onValueChange = onSetSpeed,
                        valueRange = 0.25f..4.0f,
                        modifier = Modifier.weight(1f)
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(0.25f, 0.5f, 1.0f, 1.5f, 2.0f, 3.0f)) { preset ->
                        FilterChip(
                            selected = kotlin.math.abs(selectedClip.speed - preset) < 0.05f,
                            onClick = { onSetSpeed(preset) },
                            label = { Text("${preset}x", maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }
        }

        EditSubMode.TRANSFORM -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Scale ${(selectedClip.scale * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.width(84.dp)
                    )
                    Slider(
                        value = selectedClip.scale.coerceIn(0.35f, 2.5f),
                        onValueChange = { s ->
                            onSetTransform(selectedClip.positionX, selectedClip.positionY, s, selectedClip.opacity)
                        },
                        valueRange = 0.35f..2.5f,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Opacity ${(selectedClip.opacity * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.width(84.dp)
                    )
                    Slider(
                        value = selectedClip.opacity.coerceIn(0.1f, 1f),
                        onValueChange = { op ->
                            onSetTransform(selectedClip.positionX, selectedClip.positionY, selectedClip.scale, op)
                        },
                        valueRange = 0.1f..1f,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Pos X ${(selectedClip.positionX * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.width(84.dp)
                    )
                    Slider(
                        value = selectedClip.positionX.coerceIn(-1f, 1f),
                        onValueChange = { x ->
                            onSetTransform(x, selectedClip.positionY, selectedClip.scale, selectedClip.opacity)
                        },
                        valueRange = -1f..1f,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Pos Y ${(selectedClip.positionY * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.width(84.dp)
                    )
                    Slider(
                        value = selectedClip.positionY.coerceIn(-1f, 1f),
                        onValueChange = { y ->
                            onSetTransform(selectedClip.positionX, y, selectedClip.scale, selectedClip.opacity)
                        },
                        valueRange = -1f..1f,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        EditSubMode.AUDIO -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onToggleMute, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(
                            imageVector = if (selectedClip.isMuted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                            contentDescription = "Mute clip audio"
                        )
                    }
                    Text("${(selectedClip.volume * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                    Slider(
                        value = selectedClip.volume.coerceIn(0f, 1.5f),
                        onValueChange = onSetVolume,
                        valueRange = 0f..1.5f,
                        modifier = Modifier.weight(1f)
                    )
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(VoiceEffectType.entries) { fx ->
                        FilterChip(
                            selected = selectedClip.voiceEffect == fx,
                            onClick = { onSetVoiceEffect(fx) },
                            label = { Text(fx.label, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }
        }

        EditSubMode.CHROMA -> {
            val ck = selectedClip.chromaKey
            val quickSwatches = listOf(
                0xFF00FF00L to "Green",
                0xFF0066FFL to "Blue",
                0xFFFF2222L to "Red",
                0xFFFFFFFFL to "White",
                0xFF000000L to "Black"
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LazyRow(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        Switch(
                            checked = ck.enabled,
                            onCheckedChange = { enabled ->
                                onUpdateChromaKey(enabled, ck.keyColorArgb, ck.tolerance, ck.softness)
                            },
                            modifier = Modifier.testTag("chroma_enable_switch")
                        )
                    }
                    item {
                        FilledTonalButton(
                            onClick = {
                                onToggleChromaPicker()
                                onDismissPopup?.invoke()
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("chroma_color_picker_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(Color(ck.keyColorArgb.toInt()))
                                    .border(1.dp, Color.White, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Filled.Colorize,
                                contentDescription = "Color picker",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isChromaPickerActive) "Picking..." else "Color Picker",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    items(quickSwatches) { (colorArgb, label) ->
                        val isChosen = ck.keyColorArgb == colorArgb
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(colorArgb.toInt()))
                                .border(
                                    width = if (isChosen) 2.5.dp else 1.dp,
                                    color = if (isChosen) MaterialTheme.colorScheme.primary else Color.Gray,
                                    shape = CircleShape
                                )
                                .clickable {
                                    onUpdateChromaKey(true, colorArgb, ck.tolerance, ck.softness)
                                }
                                .testTag("chroma_swatch_$label")
                        )
                    }
                    item {
                        TextButton(
                            onClick = {
                                if (isChromaPickerActive) onToggleChromaPicker()
                                onUpdateChromaKey(false, 0xFF00FF00L, 0.25f, 0.10f)
                            },
                            modifier = Modifier.testTag("chroma_reset_button")
                        ) {
                            Text("Reset", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Intensity",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.width(58.dp)
                    )
                    Slider(
                        value = ck.tolerance.coerceIn(0f, 1f),
                        onValueChange = { intensity ->
                            onUpdateChromaKey(true, ck.keyColorArgb, intensity, ck.softness)
                        },
                        valueRange = 0f..1f,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chroma_intensity_slider")
                    )
                    Text(
                        text = "${(ck.tolerance * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.width(38.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Shadow",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.width(58.dp)
                    )
                    Slider(
                        value = ck.softness.coerceIn(0f, 1f),
                        onValueChange = { shadow ->
                            onUpdateChromaKey(true, ck.keyColorArgb, ck.tolerance, shadow)
                        },
                        valueRange = 0f..1f,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chroma_shadow_slider")
                    )
                    Text(
                        text = "${(ck.softness * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.width(38.dp)
                    )
                }
            }
        }

        EditSubMode.KEYFRAMES -> {
            var selectedProp by remember { mutableStateOf(KeyframeProperty.SCALE) }
            var selectedEasing by remember { mutableStateOf(KeyframeEasing.EASE_IN_OUT) }
            val propValue = when (selectedProp) {
                KeyframeProperty.POSITION_X -> selectedClip.positionX
                KeyframeProperty.POSITION_Y -> selectedClip.positionY
                KeyframeProperty.SCALE -> selectedClip.scale
                KeyframeProperty.ROTATION -> selectedClip.rotationDegrees
                KeyframeProperty.OPACITY -> selectedClip.opacity
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(KeyframeProperty.entries) { prop ->
                        FilterChip(
                            selected = selectedProp == prop,
                            onClick = { selectedProp = prop },
                            label = { Text(prop.label, maxLines = 1, softWrap = false) }
                        )
                    }
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(KeyframeEasing.entries) { ease ->
                        FilterChip(
                            selected = selectedEasing == ease,
                            onClick = { selectedEasing = ease },
                            label = { Text(ease.label, maxLines = 1, softWrap = false) }
                        )
                    }
                    item {
                        FilledTonalButton(
                            onClick = { onAddKeyframe(selectedProp, propValue, selectedEasing) }
                        ) {
                            Icon(Icons.Filled.Diamond, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("+ Keyframe", maxLines = 1, softWrap = false)
                        }
                    }
                }
                if (selectedClip.keyframes.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(selectedClip.keyframes, key = { it.id }) { kf ->
                            FilterChip(
                                selected = true,
                                onClick = { onDeleteKeyframe(kf.id) },
                                label = {
                                    Text(
                                        "${kf.property.label}@${TimeFormatter.formatDuration(kf.timeOffsetMs)} ✕",
                                        maxLines = 1,
                                        softWrap = false
                                    )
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
fun CanvasPanel(
    canvas: CanvasSettings,
    onSelectAspectRatio: (AspectRatioPreset) -> Unit,
    onSelectFitMode: (CanvasFitMode) -> Unit,
    onSelectBackground: (CanvasBackgroundMode, Long?) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(AspectRatioPreset.entries) { preset ->
                FilterChip(
                    selected = canvas.aspectRatio == preset,
                    onClick = { onSelectAspectRatio(preset) },
                    label = { Text(preset.label, maxLines = 1, softWrap = false) }
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(CanvasFitMode.entries) { fit ->
                FilterChip(
                    selected = canvas.fitMode == fit,
                    onClick = { onSelectFitMode(fit) },
                    label = { Text(fit.label, maxLines = 1, softWrap = false) }
                )
            }
            items(CanvasBackgroundMode.entries) { bg ->
                FilterChip(
                    selected = canvas.backgroundMode == bg,
                    onClick = { onSelectBackground(bg, null) },
                    label = { Text("Bg: ${bg.label}", maxLines = 1, softWrap = false) }
                )
            }
            val customSwatches = listOf(0xFF1E2334L, 0xFF0F766EL, 0xFF7C3AEDL, 0xFFBE123CL, 0xFF1D4ED8L)
            items(customSwatches) { argb ->
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(argb.toInt()))
                        .border(
                            width = if (canvas.backgroundMode == CanvasBackgroundMode.CUSTOM && canvas.customColorArgb == argb) 2.5.dp else 1.dp,
                            color = if (canvas.backgroundMode == CanvasBackgroundMode.CUSTOM && canvas.customColorArgb == argb) MaterialTheme.colorScheme.primary else Color.Gray,
                            shape = CircleShape
                        )
                        .clickable { onSelectBackground(CanvasBackgroundMode.CUSTOM, argb) }
                )
            }
        }
    }
}

@Composable
fun StickersPanel(
    stickerLayers: List<StickerOverlayItem>,
    selectedSticker: StickerOverlayItem?,
    onSelectSticker: (String?) -> Unit,
    onAddSticker: (String, String) -> Unit,
    onUpdateSticker: ((StickerOverlayItem) -> StickerOverlayItem) -> Unit,
    onDuplicateSticker: () -> Unit,
    onDeleteSticker: () -> Unit,
    onDeleteStickerLayer: (String) -> Unit,
    onPreviewLayerAnimation: (Long, Long, Long, String) -> Unit = { _, _, _, _ -> }
) {
    val curated = remember {
        listOf(
            "🔥" to "Fire",
            "✨" to "Sparkle",
            "⚡" to "Bolt",
            "🎬" to "Clapper",
            "❤️" to "Heart",
            "🚀" to "Rocket",
            "⭐" to "Star",
            "💯" to "100",
            "🎵" to "Note",
            "😎" to "Cool"
        )
    }
    var showStickerAnim by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(curated) { (emoji, label) ->
                FilledTonalButton(
                    onClick = { onAddSticker(emoji, label) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(text = emoji, fontSize = 18.sp, maxLines = 1, softWrap = false)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = label, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                }
            }
        }

        if (stickerLayers.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(stickerLayers, key = { it.id }) { st ->
                    FilterChip(
                        selected = st.id == selectedSticker?.id,
                        onClick = { onSelectSticker(st.id) },
                        label = {
                            Text(
                                text = "${st.emojiOrCode} ${st.label}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { onDeleteStickerLayer(st.id) },
                                modifier = Modifier
                                    .size(22.dp)
                                    .testTag("delete_sticker_chip_${st.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Delete ${st.label}",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    )
                }
                if (selectedSticker != null) {
                    item {
                        FilterChip(
                            selected = showStickerAnim,
                            onClick = { showStickerAnim = !showStickerAnim },
                            label = { Text("Animate", maxLines = 1, softWrap = false) },
                            modifier = Modifier.testTag("sticker_animate_toggle")
                        )
                    }
                }
            }
        }

        if (selectedSticker != null) {
            if (showStickerAnim) {
                LayerAnimationControlsPanel(
                    settings = selectedSticker.layerAnimation,
                    maxDurationMs = selectedSticker.durationMs,
                    onUpdate = { next -> onUpdateSticker { it.copy(layerAnimation = next) } },
                    onPreviewPhase = { phase ->
                        onPreviewLayerAnimation(
                            selectedSticker.startTimeMs,
                            selectedSticker.durationMs,
                            selectedSticker.layerAnimation.outDurationMs,
                            phase
                        )
                    },
                    testTagPrefix = "sticker_anim"
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "Size",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.width(50.dp)
                    )
                    Slider(
                        value = selectedSticker.scale.coerceIn(0.4f, 2.5f),
                        onValueChange = { s -> onUpdateSticker { it.copy(scale = s) } },
                        valueRange = 0.4f..2.5f,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDuplicateSticker,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Duplicate sticker")
                    }
                    IconButton(
                        onClick = onDeleteSticker,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("delete_sticker_button")
                    ) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = "Delete sticker",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "Opacity",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.width(50.dp)
                    )
                    Slider(
                        value = selectedSticker.opacity.coerceIn(0.1f, 1f),
                        onValueChange = { op -> onUpdateSticker { it.copy(opacity = op) } },
                        valueRange = 0.1f..1f,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Dur ${TimeFormatter.formatDuration(selectedSticker.durationMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false
                    )
                    IconButton(
                        onClick = {
                            onUpdateSticker { it.copy(durationMs = (it.durationMs - 500L).coerceAtLeast(300L)) }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("sticker_duration_decrease_button")
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = "Decrease sticker duration")
                    }
                    Slider(
                        value = selectedSticker.durationMs.coerceIn(300L, 60_000L).toFloat(),
                        onValueChange = { d -> onUpdateSticker { it.copy(durationMs = d.toLong()) } },
                        valueRange = 300f..60_000f,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            onUpdateSticker { it.copy(durationMs = (it.durationMs + 500L).coerceAtMost(60_000L)) }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("sticker_duration_increase_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Increase sticker duration")
                    }
                }
            }
        }
    }
}

@Composable
fun ImageOverlayPanel(
    imageOverlays: List<ImageOverlayItem>,
    selectedOverlay: ImageOverlayItem?,
    onSelectOverlay: (String?) -> Unit,
    onImportImageOverlay: (Uri) -> Unit,
    onUpdateOverlay: ((ImageOverlayItem) -> ImageOverlayItem) -> Unit,
    onDuplicateOverlay: () -> Unit,
    onDeleteOverlay: () -> Unit,
    onDeleteOverlayById: (String) -> Unit,
    onPreviewLayerAnimation: (Long, Long, Long, String) -> Unit = { _, _, _, _ -> }
) {
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onImportImageOverlay(uri)
    }
    var showOverlayAnim by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilledTonalButton(
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.testTag("overlay_add_image_button")
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Image Overlay", maxLines = 1, softWrap = false)
                }
            }

            if (selectedOverlay != null) {
                item {
                    FilterChip(
                        selected = showOverlayAnim,
                        onClick = { showOverlayAnim = !showOverlayAnim },
                        label = { Text("Animate", maxLines = 1, softWrap = false) },
                        modifier = Modifier.testTag("overlay_animate_toggle")
                    )
                }
                item {
                    IconButton(
                        onClick = onDuplicateOverlay,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Duplicate overlay")
                    }
                }
                item {
                    IconButton(
                        onClick = onDeleteOverlay,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("delete_image_overlay_button")
                    ) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = "Delete overlay",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        if (imageOverlays.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(imageOverlays, key = { it.id }) { img ->
                    FilterChip(
                        selected = img.id == selectedOverlay?.id,
                        onClick = { onSelectOverlay(img.id) },
                        label = {
                            Text(
                                text = img.displayName,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { onDeleteOverlayById(img.id) },
                                modifier = Modifier
                                    .size(22.dp)
                                    .testTag("delete_overlay_chip_${img.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Delete ${img.displayName}",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    )
                }
            }
        }

        if (selectedOverlay != null) {
            if (showOverlayAnim) {
                LayerAnimationControlsPanel(
                    settings = selectedOverlay.layerAnimation,
                    maxDurationMs = selectedOverlay.durationMs,
                    onUpdate = { next -> onUpdateOverlay { it.copy(layerAnimation = next) } },
                    onPreviewPhase = { phase ->
                        onPreviewLayerAnimation(
                            selectedOverlay.startTimeMs,
                            selectedOverlay.durationMs,
                            selectedOverlay.layerAnimation.outDurationMs,
                            phase
                        )
                    },
                    testTagPrefix = "image_anim"
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Scale",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.width(48.dp)
                    )
                    Slider(
                        value = selectedOverlay.scale.coerceIn(0.2f, 1.5f),
                        onValueChange = { s -> onUpdateOverlay { it.copy(scale = s) } },
                        valueRange = 0.2f..1.5f,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Opacity", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                    Slider(
                        value = selectedOverlay.opacity.coerceIn(0.1f, 1f),
                        onValueChange = { op -> onUpdateOverlay { it.copy(opacity = op) } },
                        valueRange = 0.1f..1f,
                        modifier = Modifier.weight(1f)
                    )
                    Text("Rot", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                    Slider(
                        value = selectedOverlay.rotationDegrees.coerceIn(-180f, 180f),
                        onValueChange = { r -> onUpdateOverlay { it.copy(rotationDegrees = r) } },
                        valueRange = -180f..180f,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Dur ${TimeFormatter.formatDuration(selectedOverlay.durationMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false
                    )
                    IconButton(
                        onClick = {
                            onUpdateOverlay { it.copy(durationMs = (it.durationMs - 500L).coerceAtLeast(300L)) }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("overlay_duration_decrease_button")
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = "Decrease overlay duration")
                    }
                    Slider(
                        value = selectedOverlay.durationMs.coerceIn(300L, 60_000L).toFloat(),
                        onValueChange = { d -> onUpdateOverlay { it.copy(durationMs = d.toLong()) } },
                        valueRange = 300f..60_000f,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            onUpdateOverlay { it.copy(durationMs = (it.durationMs + 500L).coerceAtMost(60_000L)) }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("overlay_duration_increase_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Increase overlay duration")
                    }
                }
            }
        }
    }
}
