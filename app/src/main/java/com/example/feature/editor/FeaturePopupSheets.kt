package com.example.feature.editor

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Rotate90DegreesCw
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.designsystem.CoralStudio
import com.example.core.designsystem.CyanElectric
import com.example.core.designsystem.MonoTimeStyle
import com.example.core.designsystem.SuccessGreen
import com.example.core.designsystem.VioletFx
import com.example.core.designsystem.WarningAmber
import com.example.core.model.AspectRatioPreset
import com.example.core.util.TimeFormatter
import com.example.domain.model.AdjustmentSettings
import com.example.domain.model.CanvasBackgroundMode
import com.example.domain.model.CanvasFitMode
import com.example.domain.model.ComboAnimationPreset
import com.example.domain.model.CropRectData
import com.example.domain.model.ImageOverlayItem
import com.example.domain.model.InAnimationPreset
import com.example.domain.model.KeyframeEasing
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.LayerAnimationSettings
import com.example.domain.model.MaskSettings
import com.example.domain.model.OutAnimationPreset
import com.example.domain.model.StickerOverlayItem
import com.example.domain.model.TextOverlayItem
import com.example.domain.model.TransitionPreset
import com.example.domain.model.VideoEffectPreset
import com.example.domain.model.VideoFilterPreset
import com.example.domain.model.VideoMaskPreset
import com.example.domain.model.VoiceEffectType
import com.example.engine.audio.SoundEffectPreset
import com.example.feature.audio.AudioEditorPanel
import com.example.feature.effects.EffectsPanel
import com.example.feature.filters.AdjustmentsPanel
import com.example.feature.filters.FiltersPanel
import com.example.feature.mask.MaskPanel
import com.example.feature.text.TextEditorPanel
import com.example.feature.transitions.TransitionsPanel

private val PopupFilterMagenta = Color(0xFFEC4899)
private val PopupMaskLime = Color(0xFF84CC16)
private val PopupStickerBlue = Color(0xFF0EA5E9)

@Composable
fun ResponsiveTransportBar(
    playheadMillis: Long,
    totalDurationMillis: Long,
    isPlaying: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    onStepBackward: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onStepForward: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        val isCompactWidth = maxWidth < 395.dp
        val isUltraNarrow = maxWidth < 345.dp
        val actionW = when {
            isUltraNarrow -> 36.dp
            isCompactWidth -> 40.dp
            else -> 44.dp
        }
        val playW = when {
            isUltraNarrow -> 40.dp
            isCompactWidth -> 44.dp
            else -> 46.dp
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (isCompactWidth) {
                Column(
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(end = 4.dp)
                ) {
                    Text(
                        text = TimeFormatter.formatTimestampPrecise(playheadMillis),
                        style = MonoTimeStyle.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Text(
                        text = "/ ${TimeFormatter.formatTimestampPrecise(totalDurationMillis)}",
                        style = MonoTimeStyle.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            } else {
                Text(
                    text = "${TimeFormatter.formatTimestampPrecise(playheadMillis)} / ${
                        TimeFormatter.formatTimestampPrecise(totalDurationMillis)
                    }",
                    style = MonoTimeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                TransportActionButton(
                    icon = Icons.Filled.SkipPrevious,
                    contentDescription = "Previous frame",
                    tint = MaterialTheme.colorScheme.onSurface,
                    onClick = onStepBackward,
                    widthDp = actionW
                )
                Box(
                    modifier = Modifier
                        .size(width = playW, height = 44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable(role = Role.Button, onClick = onTogglePlayPause)
                        .semantics { contentDescription = if (isPlaying) "Pause" else "Play" }
                        .testTag("editor_play_pause_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                TransportActionButton(
                    icon = Icons.Filled.SkipNext,
                    contentDescription = "Next frame",
                    tint = MaterialTheme.colorScheme.onSurface,
                    onClick = onStepForward,
                    widthDp = actionW
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                TransportActionButton(
                    icon = Icons.AutoMirrored.Filled.Undo,
                    contentDescription = "Undo",
                    tint = if (canUndo) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                    enabled = canUndo,
                    onClick = onUndo,
                    widthDp = actionW,
                    testTag = "editor_undo_button"
                )
                TransportActionButton(
                    icon = Icons.AutoMirrored.Filled.Redo,
                    contentDescription = "Redo",
                    tint = if (canRedo) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                    enabled = canRedo,
                    onClick = onRedo,
                    widthDp = actionW,
                    testTag = "editor_redo_button"
                )
                TransportActionButton(
                    icon = Icons.Filled.Fullscreen,
                    contentDescription = "Fullscreen preview",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = onToggleFullscreen,
                    widthDp = actionW,
                    testTag = "editor_fullscreen_button"
                )
            }
        }
    }
}

@Composable
private fun TransportActionButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    widthDp: androidx.compose.ui.unit.Dp,
    enabled: Boolean = true,
    testTag: String? = null
) {
    Box(
        modifier = Modifier
            .size(width = widthDp, height = 44.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription }
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompactQuickToolStrip(
    uiState: EditorUiState,
    onOpenFeaturePopup: (EditorToolTab) -> Unit,
    onSplit: () -> Unit,
    onTrim: (Long, Long) -> Unit,
    onMergeNext: () -> Unit,
    onDuplicate: () -> Unit,
    onDeleteVideoClip: () -> Unit,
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
    onToggleChromaPicker: () -> Unit,
    onUpdateAnimation: ((LayerAnimationSettings) -> LayerAnimationSettings) -> Unit,
    onPreviewClipAnimation: (String) -> Unit,
    onAddKeyframe: (KeyframeProperty, Float, KeyframeEasing) -> Unit,
    onDeleteKeyframe: (String) -> Unit,
    onUpdateMask: ((MaskSettings) -> MaskSettings) -> Unit,
    onResetMask: () -> Unit,
    onPreviewTransition: () -> Unit,
    onClearTransition: () -> Unit,
    onPreviewEffect: () -> Unit,
    onDeleteEffect: () -> Unit,
    onClearFilter: () -> Unit,
    onAddText: (String) -> Unit,
    onDeleteText: () -> Unit,
    onDeleteSticker: () -> Unit,
    onDeleteOverlay: () -> Unit,
    onSplitAudio: () -> Unit,
    onDeleteAudio: () -> Unit,
    onResetAdjustments: () -> Unit
) {
    val selectedClip = uiState.selectedVideoClip
    var popupEditSubMode by remember { mutableStateOf<EditSubMode?>(null) }
    var showCropDialog by remember { mutableStateOf(false) }

    if (showCropDialog && selectedClip != null) {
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

    if (popupEditSubMode != null && selectedClip != null) {
        val activeSub = popupEditSubMode!!
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { popupEditSubMode = null },
            sheetState = sheetState,
            sheetMaxWidth = 640.dp,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentWindowInsets = { WindowInsets(0) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 14.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                PopupSheetHeader(
                    title = activeSub.label,
                    subtitle = selectedClip.displayName,
                    accentColor = CyanElectric,
                    onClose = { popupEditSubMode = null }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(6.dp))
                EditSubToolContent(
                    mode = activeSub,
                    selectedClip = selectedClip,
                    onTrim = onTrim,
                    onSetSpeed = onSetSpeed,
                    onSetTransform = onSetTransform,
                    onToggleMute = onToggleMute,
                    onSetVolume = onSetVolume,
                    onSetVoiceEffect = onSetVoiceEffect,
                    onUpdateChromaKey = onUpdateChromaKey,
                    isChromaPickerActive = uiState.isChromaColorPickerActive,
                    onToggleChromaPicker = onToggleChromaPicker,
                    onUpdateAnimation = onUpdateAnimation,
                    onPreviewAnimation = { phase ->
                        popupEditSubMode = null
                        onPreviewClipAnimation(phase)
                    },
                    onAddKeyframe = onAddKeyframe,
                    onDeleteKeyframe = onDeleteKeyframe,
                    onDismissPopup = { popupEditSubMode = null }
                )
            }
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 2.dp),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        if (uiState.selectedTool == EditorToolTab.EDIT) {
            if (selectedClip == null) {
                Text(
                    text = "Import a video or image clip to start editing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            QuickStripActionChip("Split", Icons.Filled.ContentCut, onClick = onSplit, testTag = "edit_split_button")
                        }
                        item {
                            val hasClipAnim = selectedClip.clipAnimation.inPreset != InAnimationPreset.NONE ||
                                selectedClip.clipAnimation.outPreset != OutAnimationPreset.NONE ||
                                selectedClip.clipAnimation.comboPreset != ComboAnimationPreset.NONE
                            QuickStripActionChip("Animate", Icons.Filled.AutoAwesome, highlighted = hasClipAnim, onClick = { popupEditSubMode = EditSubMode.ANIMATION })
                        }
                        item {
                            QuickStripActionChip("Trim", Icons.Filled.ContentCut, onClick = { popupEditSubMode = EditSubMode.TRIM })
                        }
                        item {
                            QuickStripActionChip("Speed", Icons.Filled.Speed, highlighted = kotlin.math.abs(selectedClip.speed - 1f) > 0.05f, onClick = { popupEditSubMode = EditSubMode.SPEED })
                        }
                        item {
                            QuickStripActionChip("Chroma Key", Icons.Filled.Colorize, highlighted = selectedClip.chromaKey.enabled, onClick = { popupEditSubMode = EditSubMode.CHROMA })
                        }
                        item {
                            QuickStripActionChip("Transform", Icons.Filled.Tune, onClick = { popupEditSubMode = EditSubMode.TRANSFORM })
                        }
                        item {
                            QuickStripActionChip("Vol/Voice", Icons.Filled.VolumeUp, highlighted = selectedClip.isMuted || selectedClip.voiceEffect != VoiceEffectType.NONE, onClick = { popupEditSubMode = EditSubMode.AUDIO })
                        }
                        item {
                            QuickStripActionChip("Keyframes", Icons.Filled.Diamond, highlighted = selectedClip.keyframes.isNotEmpty(), onClick = { popupEditSubMode = EditSubMode.KEYFRAMES })
                        }
                        item {
                            QuickStripActionChip(
                                label = when {
                                    uiState.isProcessingClip -> "Reversing..."
                                    selectedClip.isReversed -> "Reversed"
                                    else -> "Reverse"
                                },
                                icon = Icons.Filled.Replay,
                                highlighted = selectedClip.isReversed,
                                enabled = !uiState.isProcessingClip,
                                onClick = onToggleReverse,
                                testTag = "edit_reverse_clip_button"
                            )
                        }
                        item {
                            QuickStripActionChip("Crop", Icons.Filled.Crop, onClick = { showCropDialog = true })
                        }
                        item {
                            QuickStripActionChip("Rotate", Icons.Filled.Rotate90DegreesCw, onClick = onRotate90)
                        }
                        item {
                            QuickStripActionChip("Flip H", Icons.Filled.Flip, onClick = onFlipH)
                        }
                        item {
                            QuickStripActionChip("Flip V", Icons.Filled.Flip, onClick = onFlipV)
                        }
                        item {
                            QuickStripActionChip("Freeze", Icons.Filled.PauseCircleOutline, onClick = onFreezeFrame)
                        }
                        item {
                            QuickStripActionChip("Duplicate", Icons.Filled.ContentCopy, onClick = onDuplicate)
                        }
                        item {
                            QuickStripActionChip("Merge", Icons.Filled.MergeType, onClick = onMergeNext)
                        }
                        item {
                            IconButton(onClick = { onMoveClip(-1) }, modifier = Modifier.size(38.dp)) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Move clip left", modifier = Modifier.size(18.dp))
                            }
                        }
                        item {
                            IconButton(onClick = { onMoveClip(1) }, modifier = Modifier.size(38.dp)) {
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Move clip right", modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    IconButton(
                        onClick = onDeleteVideoClip,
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
            }
        } else {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    FilledTonalButton(
                        onClick = { onOpenFeaturePopup(uiState.selectedTool) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("open_feature_popup_${uiState.selectedTool.name}")
                    ) {
                        Text(
                            text = "Open ${uiState.selectedTool.label}",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                when (uiState.selectedTool) {
                    EditorToolTab.MASK -> {
                        val mask = selectedClip?.mask
                        if (mask != null && mask.preset != VideoMaskPreset.NONE) {
                            item {
                                FilterChip(
                                    selected = true,
                                    onClick = { onOpenFeaturePopup(EditorToolTab.MASK) },
                                    label = { Text(mask.preset.label, maxLines = 1, softWrap = false) }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = mask.inverted,
                                    onClick = { onUpdateMask { it.copy(inverted = !it.inverted) } },
                                    label = { Text("Invert", maxLines = 1, softWrap = false) }
                                )
                            }
                            item {
                                TextButton(onClick = onResetMask) {
                                    Text("Clear", color = MaterialTheme.colorScheme.error, maxLines = 1, softWrap = false)
                                }
                            }
                            item {
                                Text(
                                    text = "Drag guide on video to move",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    EditorToolTab.TRANSITIONS -> {
                        val tr = selectedClip?.transitionOut
                        if (tr != null && tr.preset != TransitionPreset.NONE) {
                            item {
                                FilterChip(
                                    selected = true,
                                    onClick = { onOpenFeaturePopup(EditorToolTab.TRANSITIONS) },
                                    label = { Text(tr.preset.label, maxLines = 1, softWrap = false) }
                                )
                            }
                            item {
                                QuickStripActionChip("Preview", Icons.Filled.PlayArrow, onClick = onPreviewTransition)
                            }
                            item {
                                TextButton(onClick = onClearTransition) {
                                    Text("Clear", color = MaterialTheme.colorScheme.error, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }

                    EditorToolTab.EFFECTS -> {
                        val fx = selectedClip?.effect
                        if (fx != null && fx.preset != VideoEffectPreset.NONE) {
                            item {
                                FilterChip(
                                    selected = true,
                                    onClick = { onOpenFeaturePopup(EditorToolTab.EFFECTS) },
                                    label = { Text(fx.preset.label, maxLines = 1, softWrap = false) }
                                )
                            }
                            item {
                                QuickStripActionChip("Play", Icons.Filled.PlayArrow, onClick = onPreviewEffect)
                            }
                            item {
                                TextButton(onClick = onDeleteEffect) {
                                    Text("Remove", color = MaterialTheme.colorScheme.error, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }

                    EditorToolTab.FILTERS -> {
                        val flt = selectedClip?.filter
                        if (flt != null && flt.preset != VideoFilterPreset.NONE) {
                            item {
                                FilterChip(
                                    selected = true,
                                    onClick = { onOpenFeaturePopup(EditorToolTab.FILTERS) },
                                    label = { Text(flt.preset.label, maxLines = 1, softWrap = false) }
                                )
                            }
                            item {
                                TextButton(onClick = onClearFilter) {
                                    Text("Clear", color = MaterialTheme.colorScheme.error, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }

                    EditorToolTab.TEXT -> {
                        item {
                            QuickStripActionChip("+ Text", Icons.Filled.Add, onClick = { onAddText("New Title") })
                        }
                        uiState.selectedTextLayer?.let { txt ->
                            item {
                                FilterChip(
                                    selected = true,
                                    onClick = { onOpenFeaturePopup(EditorToolTab.TEXT) },
                                    label = { Text(txt.text.take(18), maxLines = 1, softWrap = false) }
                                )
                            }
                            item {
                                TextButton(onClick = onDeleteText) {
                                    Text("Delete", color = MaterialTheme.colorScheme.error, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }

                    EditorToolTab.STICKERS -> {
                        uiState.selectedStickerLayer?.let { st ->
                            item {
                                FilterChip(
                                    selected = true,
                                    onClick = { onOpenFeaturePopup(EditorToolTab.STICKERS) },
                                    label = { Text("${st.emojiOrCode} ${st.label}", maxLines = 1, softWrap = false) }
                                )
                            }
                            item {
                                TextButton(onClick = onDeleteSticker) {
                                    Text("Delete", color = MaterialTheme.colorScheme.error, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }

                    EditorToolTab.OVERLAY -> {
                        uiState.selectedImageOverlay?.let { ov ->
                            item {
                                FilterChip(
                                    selected = true,
                                    onClick = { onOpenFeaturePopup(EditorToolTab.OVERLAY) },
                                    label = { Text(ov.displayName.take(16), maxLines = 1, softWrap = false) }
                                )
                            }
                            item {
                                TextButton(onClick = onDeleteOverlay) {
                                    Text("Delete", color = MaterialTheme.colorScheme.error, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }

                    EditorToolTab.AUDIO -> {
                        uiState.selectedAudioClip?.let { aud ->
                            item {
                                FilterChip(
                                    selected = true,
                                    onClick = { onOpenFeaturePopup(EditorToolTab.AUDIO) },
                                    label = { Text(aud.displayName.take(16), maxLines = 1, softWrap = false) }
                                )
                            }
                            item {
                                QuickStripActionChip("Split", Icons.Filled.ContentCut, onClick = onSplitAudio)
                            }
                            item {
                                TextButton(onClick = onDeleteAudio) {
                                    Text("Delete", color = MaterialTheme.colorScheme.error, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }

                    EditorToolTab.CANVAS -> {
                        item {
                            FilterChip(
                                selected = true,
                                onClick = { onOpenFeaturePopup(EditorToolTab.CANVAS) },
                                label = { Text(uiState.timeline.canvas.aspectRatio.label, maxLines = 1, softWrap = false) }
                            )
                        }
                    }

                    EditorToolTab.ADJUST -> {
                        item {
                            TextButton(onClick = onResetAdjustments) {
                                Text("Reset Color", maxLines = 1, softWrap = false)
                            }
                        }
                    }

                    EditorToolTab.EDIT -> Unit
                }
            }
        }
    }
}

@Composable
private fun QuickStripActionChip(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    highlighted: Boolean = false,
    enabled: Boolean = true,
    testTag: String? = null
) {
    FilterChip(
        selected = highlighted,
        onClick = onClick,
        enabled = enabled,
        leadingIcon = {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(15.dp))
        },
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                softWrap = false
            )
        },
        modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeaturePopupSheetHost(
    uiState: EditorUiState,
    onDismiss: () -> Unit,
    onSelectAudio: (String) -> Unit,
    onImportAudio: (Uri) -> Unit,
    onExtractVideoAudio: () -> Unit,
    onStartVoiceover: () -> Unit,
    onStopVoiceover: () -> Unit,
    onPermissionDenied: (String) -> Unit,
    onAddSoundEffect: (SoundEffectPreset) -> Unit,
    onUpdateAudio: ((com.example.domain.model.AudioClipItem) -> com.example.domain.model.AudioClipItem) -> Unit,
    onSetAudioDuration: (Long) -> Unit,
    onSplitAudio: () -> Unit,
    onDeleteAudio: () -> Unit,
    onDeleteAudioById: (String) -> Unit,
    onSelectText: (String?) -> Unit,
    onAddText: (String) -> Unit,
    onUpdateText: ((TextOverlayItem) -> TextOverlayItem) -> Unit,
    onDeleteText: () -> Unit,
    onDeleteTextById: (String) -> Unit,
    onSelectSticker: (String?) -> Unit,
    onAddSticker: (String, String) -> Unit,
    onUpdateSticker: ((StickerOverlayItem) -> StickerOverlayItem) -> Unit,
    onDuplicateSticker: () -> Unit,
    onDeleteSticker: () -> Unit,
    onDeleteStickerLayer: (String) -> Unit,
    onSelectOverlay: (String?) -> Unit,
    onImportImageOverlay: (Uri) -> Unit,
    onUpdateOverlay: ((ImageOverlayItem) -> ImageOverlayItem) -> Unit,
    onDuplicateOverlay: () -> Unit,
    onDeleteOverlay: () -> Unit,
    onDeleteOverlayById: (String) -> Unit,
    onSelectFilter: (VideoFilterPreset, Float) -> Unit,
    onSetEffect: (VideoEffectPreset, Float, Long, Long?) -> Unit,
    onDeleteEffect: () -> Unit,
    onPreviewEffect: () -> Unit,
    onSetTransition: (TransitionPreset, Long) -> Unit,
    onPreviewTransition: () -> Unit,
    onSelectMask: (VideoMaskPreset) -> Unit,
    onUpdateMask: ((MaskSettings) -> MaskSettings) -> Unit,
    onResetMask: () -> Unit,
    onSelectAspectRatio: (AspectRatioPreset) -> Unit,
    onSelectFitMode: (CanvasFitMode) -> Unit,
    onSelectBackground: (CanvasBackgroundMode, Long?) -> Unit,
    onUpdateAdjustments: ((AdjustmentSettings) -> AdjustmentSettings) -> Unit,
    onResetAdjustments: () -> Unit,
    onPreviewLayerAnimation: (Long, Long, Long, String) -> Unit
) {
    val activeTool = uiState.activePopupTool ?: return
    if (activeTool == EditorToolTab.EDIT) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val (title, subtitle, accentColor) = remember(activeTool) {
        when (activeTool) {
            EditorToolTab.TRANSITIONS -> Triple("Transitions", "${TransitionPreset.entries.size - 1} visual transitions", CyanElectric)
            EditorToolTab.MASK -> Triple("Video Mask", "${VideoMaskPreset.entries.size - 1} animated shapes", PopupMaskLime)
            EditorToolTab.EFFECTS -> Triple("Video Effects", "${VideoEffectPreset.entries.size - 1} live FX", WarningAmber)
            EditorToolTab.FILTERS -> Triple("Color Filters", "${VideoFilterPreset.entries.size - 1} color grades", PopupFilterMagenta)
            EditorToolTab.TEXT -> Triple("Text & Animations", "Titles, typography & kinetic presets", VioletFx)
            EditorToolTab.STICKERS -> Triple("Stickers", "Animated emoji & motion combos", PopupStickerBlue)
            EditorToolTab.OVERLAY -> Triple("Image Overlay", "Picture-in-picture & blend transforms", SuccessGreen)
            EditorToolTab.AUDIO -> Triple("Audio & Voice", "Music, voiceover, SFX & fade mixer", CoralStudio)
            EditorToolTab.CANVAS -> Triple("Canvas & Ratio", "Frame proportions & background", CyanElectric)
            EditorToolTab.ADJUST -> Triple("Adjust Color", "Exposure, contrast, temperature & tint", CyanElectric)
            EditorToolTab.EDIT -> Triple("Edit", "", CyanElectric)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = 640.dp,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 14.dp)
                .verticalScroll(rememberScrollState())
        ) {
            PopupSheetHeader(
                title = title,
                subtitle = subtitle,
                accentColor = accentColor,
                onClose = onDismiss
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(6.dp))

            when (activeTool) {
                EditorToolTab.AUDIO -> AudioEditorPanel(
                    audioClips = uiState.timeline.audioClips,
                    selectedAudio = uiState.selectedAudioClip,
                    selectedVideo = uiState.selectedVideoClip,
                    isRecordingVoiceover = uiState.isRecordingVoiceover,
                    voiceoverElapsedMs = uiState.voiceoverElapsedMs,
                    onSelectAudio = onSelectAudio,
                    onImportAudio = onImportAudio,
                    onExtractVideoAudio = onExtractVideoAudio,
                    onStartVoiceover = onStartVoiceover,
                    onStopVoiceover = onStopVoiceover,
                    onPermissionDenied = onPermissionDenied,
                    onAddSoundEffect = onAddSoundEffect,
                    onUpdateAudio = onUpdateAudio,
                    onSetAudioDuration = onSetAudioDuration,
                    onSplitAudio = onSplitAudio,
                    onDeleteAudio = onDeleteAudio,
                    onDeleteAudioById = onDeleteAudioById
                )

                EditorToolTab.TEXT -> TextEditorPanel(
                    textLayers = uiState.timeline.textLayers,
                    selectedText = uiState.selectedTextLayer,
                    onSelectText = onSelectText,
                    onAddText = onAddText,
                    onUpdateText = onUpdateText,
                    onDeleteText = onDeleteText,
                    onDeleteTextById = onDeleteTextById,
                    onPreviewLayerAnimation = onPreviewLayerAnimation,
                    useGrid = true
                )

                EditorToolTab.STICKERS -> StickersPanel(
                    stickerLayers = uiState.timeline.stickerLayers,
                    selectedSticker = uiState.selectedStickerLayer,
                    onSelectSticker = onSelectSticker,
                    onAddSticker = onAddSticker,
                    onUpdateSticker = onUpdateSticker,
                    onDuplicateSticker = onDuplicateSticker,
                    onDeleteSticker = onDeleteSticker,
                    onDeleteStickerLayer = onDeleteStickerLayer,
                    onPreviewLayerAnimation = onPreviewLayerAnimation
                )

                EditorToolTab.OVERLAY -> ImageOverlayPanel(
                    imageOverlays = uiState.timeline.imageOverlays,
                    selectedOverlay = uiState.selectedImageOverlay,
                    onSelectOverlay = onSelectOverlay,
                    onImportImageOverlay = onImportImageOverlay,
                    onUpdateOverlay = onUpdateOverlay,
                    onDuplicateOverlay = onDuplicateOverlay,
                    onDeleteOverlay = onDeleteOverlay,
                    onDeleteOverlayById = onDeleteOverlayById,
                    onPreviewLayerAnimation = onPreviewLayerAnimation
                )

                EditorToolTab.FILTERS -> FiltersPanel(
                    selectedClip = uiState.selectedVideoClip,
                    onSelectFilter = onSelectFilter,
                    useGrid = true
                )

                EditorToolTab.EFFECTS -> EffectsPanel(
                    selectedClip = uiState.selectedVideoClip,
                    onSetEffect = onSetEffect,
                    onDeleteEffect = onDeleteEffect,
                    onPreviewEffect = onPreviewEffect,
                    useGrid = true
                )

                EditorToolTab.TRANSITIONS -> TransitionsPanel(
                    selectedClip = uiState.selectedVideoClip,
                    onSetTransition = onSetTransition,
                    onPreviewTransition = onPreviewTransition,
                    useGrid = true
                )

                EditorToolTab.MASK -> MaskPanel(
                    selectedClip = uiState.selectedVideoClip,
                    onSelectMask = onSelectMask,
                    onUpdateMask = onUpdateMask,
                    onResetMask = onResetMask,
                    useGrid = true
                )

                EditorToolTab.CANVAS -> CanvasPanel(
                    canvas = uiState.timeline.canvas,
                    onSelectAspectRatio = onSelectAspectRatio,
                    onSelectFitMode = onSelectFitMode,
                    onSelectBackground = onSelectBackground
                )

                EditorToolTab.ADJUST -> AdjustmentsPanel(
                    selectedClip = uiState.selectedVideoClip,
                    onUpdateAdjustments = onUpdateAdjustments,
                    onReset = onResetAdjustments
                )

                EditorToolTab.EDIT -> Unit
            }
        }
    }
}

@Composable
private fun PopupSheetHeader(
    title: String,
    subtitle: String,
    accentColor: Color,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 6.dp, height = 28.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(accentColor)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        FilledTonalButton(
            onClick = onClose,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.testTag("popup_close_button")
        ) {
            Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Done", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
        }
    }
}
