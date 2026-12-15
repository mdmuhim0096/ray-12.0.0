package com.example.feature.editor

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.designsystem.MonoTimeStyle
import com.example.core.util.TimeFormatter
import com.example.domain.model.TransitionPreset
import com.example.domain.model.VideoFilterPreset
import com.example.feature.timeline.MultiTrackTimeline
import kotlinx.coroutines.launch

@Composable
fun EditorScreen(
    viewModel: EditorViewModel,
    onNavigateBack: () -> Unit,
    onAddMedia: (projectId: String) -> Unit,
    onOpenExport: (projectId: String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val project = uiState.project
    var showRenameDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is EditorEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    if (uiState.isFullscreen) {
        BackHandler { viewModel.toggleFullscreen() }
    }

    if (showRenameDialog && project != null) {
        var nameInput by remember(project.id) { mutableStateOf(project.name) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Project") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    singleLine = true,
                    label = { Text("Project Name") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.renameProject(nameInput)
                    showRenameDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (uiState.isFullscreen) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(16.dp)
        ) {
            EditorPreviewStage(
                uiState = uiState,
                exoPlayer = viewModel.playbackEngine.player,
                onAddMedia = { project?.id?.let(onAddMedia) },
                onSelectText = viewModel::selectTextLayer,
                onDragText = { id, dx, dy ->
                    viewModel.selectTextLayer(id)
                    viewModel.updateSelectedTextLayer {
                        it.copy(
                            positionX = (it.positionX + dx).coerceIn(-1f, 1f),
                            positionY = (it.positionY + dy).coerceIn(-1f, 1f)
                        )
                    }
                },
                onResizeTextSize = { id, deltaSp ->
                    viewModel.selectTextLayer(id)
                    viewModel.updateSelectedTextLayer {
                        it.copy(fontSizeSp = (it.fontSizeSp + deltaSp).coerceIn(12f, 96f))
                    }
                },
                onSelectSticker = viewModel::selectStickerLayer,
                onDragSticker = { id, dx, dy ->
                    viewModel.selectStickerLayer(id)
                    viewModel.updateSelectedSticker {
                        it.copy(
                            positionX = (it.positionX + dx).coerceIn(-1f, 1f),
                            positionY = (it.positionY + dy).coerceIn(-1f, 1f)
                        )
                    }
                },
                onSelectImageOverlay = viewModel::selectImageOverlay,
                onDragImageOverlay = { id, dx, dy ->
                    viewModel.selectImageOverlay(id)
                    viewModel.updateSelectedImageOverlay {
                        it.copy(
                            positionX = (it.positionX + dx).coerceIn(-1f, 1f),
                            positionY = (it.positionY + dy).coerceIn(-1f, 1f)
                        )
                    }
                },
                onPickChromaColor = { argb ->
                    val currentCk = uiState.selectedVideoClip?.chromaKey
                    viewModel.updateClipChromaKey(
                        enabled = true,
                        colorArgb = argb,
                        tolerance = (currentCk?.tolerance ?: 0.25f).coerceAtLeast(0.18f),
                        softness = currentCk?.softness ?: 0.1f
                    )
                },
                onFinishChromaPicker = { viewModel.setChromaColorPickerActive(false) },
                onDragMaskCenter = { dx, dy ->
                    viewModel.updateClipMask {
                        it.copy(
                            centerX = (it.centerX + dx).coerceIn(0f, 1f),
                            centerY = (it.centerY + dy).coerceIn(0f, 1f)
                        )
                    }
                },
                onStageBackgroundTap = viewModel::clearSelection,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 64.dp)
            )

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${TimeFormatter.formatTimestampPrecise(uiState.playheadMillis)} / ${
                        TimeFormatter.formatTimestampPrecise(uiState.totalDurationMillis)
                    }",
                    style = MonoTimeStyle,
                    color = Color.White
                )
                IconButton(
                    onClick = viewModel::togglePlayPause,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                ) {
                    Icon(
                        imageVector = if (uiState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (uiState.isPlaying) "Pause" else "Play",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
                IconButton(
                    onClick = viewModel::toggleFullscreen,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloseFullscreen,
                        contentDescription = "Exit fullscreen",
                        tint = Color.White
                    )
                }
            }
        }
        return
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            EditorBottomToolbar(
                selectedTool = uiState.selectedTool,
                onSelectTool = { tool ->
                    if (tool == EditorToolTab.EDIT) {
                        viewModel.selectTool(EditorToolTab.EDIT, openPopup = false)
                    } else {
                        viewModel.openFeaturePopup(tool)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Top Studio Bar pinned above stage
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(2f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("editor_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(enabled = project != null) { showRenameDialog = true }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = project?.name ?: "Loading Project...",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = uiState.timeline.canvas.aspectRatio.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "• ${uiState.timeline.videoClips.size} clip(s)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                                if (uiState.lastSavedMillis > 0L) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Saved",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = viewModel::saveProjectNow,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Save,
                            contentDescription = "Save project",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Button(
                        onClick = { project?.id?.let(onOpenExport) },
                        enabled = project != null && uiState.timeline.videoClips.isNotEmpty(),
                        shape = RoundedCornerShape(50.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("editor_export_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Upload,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Export", style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                    }
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val isWideTablet = maxWidth >= 720.dp
                val portraitTimelineHeight = (maxHeight * 0.32f).coerceIn(150.dp, 232.dp)

                val previewComposable: @Composable (Modifier) -> Unit = { stageModifier ->
                    EditorPreviewStage(
                        uiState = uiState,
                        exoPlayer = viewModel.playbackEngine.player,
                        onAddMedia = { project?.id?.let(onAddMedia) },
                        onSelectText = viewModel::selectTextLayer,
                        onDragText = { id, dx, dy ->
                            viewModel.selectTextLayer(id)
                            viewModel.updateSelectedTextLayer {
                                it.copy(
                                    positionX = (it.positionX + dx).coerceIn(-1f, 1f),
                                    positionY = (it.positionY + dy).coerceIn(-1f, 1f)
                                )
                            }
                        },
                        onResizeTextSize = { id, deltaSp ->
                            viewModel.selectTextLayer(id)
                            viewModel.updateSelectedTextLayer {
                                it.copy(fontSizeSp = (it.fontSizeSp + deltaSp).coerceIn(12f, 96f))
                            }
                        },
                        onSelectSticker = viewModel::selectStickerLayer,
                        onDragSticker = { id, dx, dy ->
                            viewModel.selectStickerLayer(id)
                            viewModel.updateSelectedSticker {
                                it.copy(
                                    positionX = (it.positionX + dx).coerceIn(-1f, 1f),
                                    positionY = (it.positionY + dy).coerceIn(-1f, 1f)
                                )
                            }
                        },
                        onSelectImageOverlay = viewModel::selectImageOverlay,
                        onDragImageOverlay = { id, dx, dy ->
                            viewModel.selectImageOverlay(id)
                            viewModel.updateSelectedImageOverlay {
                                it.copy(
                                    positionX = (it.positionX + dx).coerceIn(-1f, 1f),
                                    positionY = (it.positionY + dy).coerceIn(-1f, 1f)
                                )
                            }
                        },
                        onPickChromaColor = { argb ->
                            val currentCk = uiState.selectedVideoClip?.chromaKey
                            viewModel.updateClipChromaKey(
                                enabled = true,
                                colorArgb = argb,
                                tolerance = (currentCk?.tolerance ?: 0.25f).coerceAtLeast(0.18f),
                                softness = currentCk?.softness ?: 0.1f
                            )
                        },
                        onFinishChromaPicker = { viewModel.setChromaColorPickerActive(false) },
                        onDragMaskCenter = { dx, dy ->
                            viewModel.updateClipMask {
                                it.copy(
                                    centerX = (it.centerX + dx).coerceIn(0f, 1f),
                                    centerY = (it.centerY + dy).coerceIn(0f, 1f)
                                )
                            }
                        },
                        onStageBackgroundTap = viewModel::clearSelection,
                        modifier = stageModifier
                    )
                }

                val transportComposable: @Composable () -> Unit = {
                    ResponsiveTransportBar(
                        playheadMillis = uiState.playheadMillis,
                        totalDurationMillis = uiState.totalDurationMillis,
                        isPlaying = uiState.isPlaying,
                        canUndo = uiState.canUndo,
                        canRedo = uiState.canRedo,
                        onStepBackward = { viewModel.stepFrame(forward = false) },
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onStepForward = { viewModel.stepFrame(forward = true) },
                        onUndo = viewModel::undo,
                        onRedo = viewModel::redo,
                        onToggleFullscreen = viewModel::toggleFullscreen
                    )
                }

                val quickStripComposable: @Composable () -> Unit = {
                    CompactQuickToolStrip(
                        uiState = uiState,
                        onOpenFeaturePopup = viewModel::openFeaturePopup,
                        onSplit = viewModel::splitClipAtPlayhead,
                        onTrim = viewModel::trimSelectedClip,
                        onMergeNext = viewModel::mergeSelectedWithNext,
                        onDuplicate = viewModel::duplicateSelectedVideoClip,
                        onDeleteVideoClip = viewModel::deleteSelectedVideoClip,
                        onMoveClip = viewModel::moveSelectedVideoClip,
                        onSetSpeed = viewModel::setClipSpeed,
                        onToggleReverse = viewModel::toggleClipReverse,
                        onFreezeFrame = viewModel::freezeFrameAtPlayhead,
                        onRotate90 = viewModel::rotateClip90,
                        onFlipH = viewModel::flipClipHorizontal,
                        onFlipV = viewModel::flipClipVertical,
                        onSetCrop = viewModel::setClipCrop,
                        onSetTransform = viewModel::setClipTransform,
                        onToggleMute = viewModel::toggleClipMute,
                        onSetVolume = viewModel::setClipVolume,
                        onSetVoiceEffect = viewModel::setClipVoiceEffect,
                        onUpdateChromaKey = viewModel::updateClipChromaKey,
                        onToggleChromaPicker = {
                            viewModel.setChromaColorPickerActive(!uiState.isChromaColorPickerActive)
                        },
                        onUpdateAnimation = viewModel::setClipAnimation,
                        onPreviewClipAnimation = viewModel::previewSelectedClipAnimation,
                        onAddKeyframe = viewModel::addOrUpdateKeyframeOnSelectedClip,
                        onDeleteKeyframe = viewModel::deleteKeyframe,
                        onUpdateMask = viewModel::updateClipMask,
                        onResetMask = viewModel::resetClipMask,
                        onPreviewTransition = viewModel::previewSelectedClipTransition,
                        onClearTransition = { viewModel.setClipTransition(TransitionPreset.NONE, 600L) },
                        onPreviewEffect = viewModel::previewSelectedClipEffect,
                        onDeleteEffect = viewModel::deleteSelectedClipEffect,
                        onClearFilter = { viewModel.setClipFilter(VideoFilterPreset.NONE, 1f) },
                        onAddText = viewModel::addTextLayer,
                        onDeleteText = viewModel::deleteSelectedTextLayer,
                        onDeleteSticker = viewModel::deleteSelectedSticker,
                        onDeleteOverlay = viewModel::deleteSelectedImageOverlay,
                        onSplitAudio = viewModel::splitSelectedAudioAtPlayhead,
                        onDeleteAudio = viewModel::deleteSelectedAudioClip,
                        onResetAdjustments = viewModel::resetClipAdjustments
                    )
                }

                val timelineComposable: @Composable (Modifier) -> Unit = { tlModifier ->
                    MultiTrackTimeline(
                        uiState = uiState,
                        onSeek = viewModel::seekTo,
                        onSelectVideoClip = viewModel::selectVideoClip,
                        onDeleteVideoClip = viewModel::deleteVideoClip,
                        onSelectAudioClip = {
                            viewModel.selectAudioClip(it)
                            viewModel.selectTool(EditorToolTab.AUDIO, openPopup = false)
                        },
                        onSelectTextLayer = {
                            viewModel.selectTextLayer(it)
                            viewModel.selectTool(EditorToolTab.TEXT, openPopup = false)
                        },
                        onSelectStickerLayer = {
                            viewModel.selectStickerLayer(it)
                            viewModel.selectTool(EditorToolTab.STICKERS, openPopup = false)
                        },
                        onSelectImageOverlay = {
                            viewModel.selectImageOverlay(it)
                            viewModel.selectTool(EditorToolTab.OVERLAY, openPopup = false)
                        },
                        onSelectEffectForClip = viewModel::selectEffectForClip,
                        onSelectFilterForClip = viewModel::selectFilterForClip,
                        onDeleteFilterForClip = viewModel::clearClipFilter,
                        onSelectMaskForClip = viewModel::selectMaskForClip,
                        onDeleteMaskForClip = viewModel::clearClipMask,
                        onTrimVideoClip = viewModel::trimSelectedClip,
                        onDragStartUndoSnapshot = viewModel::captureUndoSnapshot,
                        onMoveAudioClipBy = viewModel::moveAudioClipBy,
                        onResizeAudioDurationBy = viewModel::resizeAudioDurationBy,
                        onDeleteAudioClip = viewModel::deleteAudioClip,
                        onMoveTextLayerBy = viewModel::moveTextLayerBy,
                        onResizeTextDurationBy = viewModel::resizeTextDurationBy,
                        onDeleteTextLayer = viewModel::deleteTextLayer,
                        onMoveStickerLayerBy = viewModel::moveStickerLayerBy,
                        onResizeStickerDurationBy = viewModel::resizeStickerDurationBy,
                        onDeleteStickerLayer = viewModel::deleteStickerLayer,
                        onMoveImageOverlayBy = viewModel::moveImageOverlayBy,
                        onResizeImageOverlayDurationBy = viewModel::resizeImageOverlayDurationBy,
                        onDeleteImageOverlay = viewModel::deleteImageOverlay,
                        onMoveEffectOffsetBy = viewModel::moveEffectOffsetBy,
                        onResizeEffectDurationBy = viewModel::resizeEffectDurationBy,
                        onDeleteEffectForClip = viewModel::deleteEffectForClip,
                        onOpenTransitionsForClip = viewModel::selectTransitionForClip,
                        onClearTransitionForClip = viewModel::clearClipTransition,
                        onAddVideoMedia = { project?.id?.let(onAddMedia) },
                        onZoomChange = viewModel::setTimelineZoom,
                        onToggleSnapping = viewModel::toggleSnappingQuick,
                        modifier = tlModifier
                    )
                }

                if (isWideTablet) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .weight(0.54f)
                                .fillMaxHeight()
                        ) {
                            previewComposable(
                                Modifier
                                    .weight(1f)
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                            if (uiState.isProcessingClip) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    LinearProgressIndicator(modifier = Modifier.weight(1f))
                                    Text(
                                        text = uiState.processingMessage ?: "Processing...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            transportComposable()
                        }

                        Column(
                            modifier = Modifier
                                .weight(0.46f)
                                .fillMaxHeight()
                        ) {
                            quickStripComposable()
                            timelineComposable(
                                Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        previewComposable(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 140.dp)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )

                        if (uiState.isProcessingClip) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                LinearProgressIndicator(modifier = Modifier.weight(1f))
                                Text(
                                    text = uiState.processingMessage ?: "Processing...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        transportComposable()
                        quickStripComposable()
                        timelineComposable(
                            Modifier
                                .fillMaxWidth()
                                .height(portraitTimelineHeight)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        if (uiState.activePopupTool != null) {
            FeaturePopupSheetHost(
                uiState = uiState,
                onDismiss = viewModel::closeFeaturePopup,
                onSelectAudio = viewModel::selectAudioClip,
                onImportAudio = viewModel::importAudioFile,
                onExtractVideoAudio = viewModel::extractAudioFromSelectedVideo,
                onStartVoiceover = viewModel::startVoiceoverRecording,
                onStopVoiceover = viewModel::stopVoiceoverRecording,
                onPermissionDenied = { msg ->
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                },
                onAddSoundEffect = viewModel::addSoundEffect,
                onUpdateAudio = viewModel::updateSelectedAudioClip,
                onSetAudioDuration = viewModel::setSelectedAudioDuration,
                onSplitAudio = viewModel::splitSelectedAudioAtPlayhead,
                onDeleteAudio = viewModel::deleteSelectedAudioClip,
                onDeleteAudioById = viewModel::deleteAudioClip,
                onSelectText = viewModel::selectTextLayer,
                onAddText = viewModel::addTextLayer,
                onUpdateText = viewModel::updateSelectedTextLayer,
                onDeleteText = viewModel::deleteSelectedTextLayer,
                onDeleteTextById = viewModel::deleteTextLayer,
                onSelectSticker = viewModel::selectStickerLayer,
                onAddSticker = viewModel::addSticker,
                onUpdateSticker = viewModel::updateSelectedSticker,
                onDuplicateSticker = viewModel::duplicateSelectedSticker,
                onDeleteSticker = viewModel::deleteSelectedSticker,
                onDeleteStickerLayer = viewModel::deleteStickerLayer,
                onSelectOverlay = viewModel::selectImageOverlay,
                onImportImageOverlay = viewModel::importImageOverlay,
                onUpdateOverlay = viewModel::updateSelectedImageOverlay,
                onDuplicateOverlay = viewModel::duplicateSelectedImageOverlay,
                onDeleteOverlay = viewModel::deleteSelectedImageOverlay,
                onDeleteOverlayById = viewModel::deleteImageOverlay,
                onSelectFilter = viewModel::setClipFilter,
                onSetEffect = viewModel::setClipEffect,
                onDeleteEffect = viewModel::deleteSelectedClipEffect,
                onPreviewEffect = viewModel::previewSelectedClipEffect,
                onSetTransition = viewModel::setClipTransition,
                onPreviewTransition = viewModel::previewSelectedClipTransition,
                onSelectMask = viewModel::selectMaskPreset,
                onUpdateMask = viewModel::updateClipMask,
                onResetMask = viewModel::resetClipMask,
                onSelectAspectRatio = viewModel::setAspectRatio,
                onSelectFitMode = viewModel::setCanvasFitMode,
                onSelectBackground = viewModel::setCanvasBackground,
                onUpdateAdjustments = viewModel::updateClipAdjustments,
                onResetAdjustments = viewModel::resetClipAdjustments,
                onPreviewLayerAnimation = viewModel::previewLayerAnimation
            )
        }
    }
}

@Composable
private fun EditorBottomToolbar(
    selectedTool: EditorToolTab,
    onSelectTool: (EditorToolTab) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 3.dp
    ) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(vertical = 6.dp),
            contentPadding = PaddingValues(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(EditorToolTab.entries) { tool ->
                val isSelected = tool == selectedTool
                val icon = toolIcon(tool)
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else Color.Transparent
                        )
                        .clickable { onSelectTool(tool) }
                        .minimumInteractiveComponentSize()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("tool_tab_${tool.name}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = tool.label,
                        tint = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = tool.label,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}

private fun toolIcon(tool: EditorToolTab): ImageVector = when (tool) {
    EditorToolTab.EDIT -> Icons.Filled.ContentCut
    EditorToolTab.AUDIO -> Icons.Filled.MusicNote
    EditorToolTab.TEXT -> Icons.Filled.TextFields
    EditorToolTab.STICKERS -> Icons.Filled.EmojiEmotions
    EditorToolTab.OVERLAY -> Icons.Filled.Layers
    EditorToolTab.FILTERS -> Icons.Filled.FilterVintage
    EditorToolTab.EFFECTS -> Icons.Filled.AutoFixHigh
    EditorToolTab.TRANSITIONS -> Icons.Filled.CompareArrows
    EditorToolTab.MASK -> Icons.Filled.CropFree
    EditorToolTab.CANVAS -> Icons.Filled.AspectRatio
    EditorToolTab.ADJUST -> Icons.Filled.Tune
}
