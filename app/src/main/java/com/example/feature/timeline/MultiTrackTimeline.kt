package com.example.feature.timeline

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.core.designsystem.CoralStudio
import com.example.core.designsystem.CyanElectric
import com.example.core.designsystem.MonoTimeStyle
import com.example.core.designsystem.VioletFx
import com.example.core.util.TimeFormatter
import com.example.domain.model.AudioClipItem
import com.example.domain.model.TimelineRangeGuards
import com.example.domain.model.TransitionPreset
import com.example.domain.model.VideoClipItem
import com.example.domain.model.VideoEffectPreset
import com.example.domain.model.VideoFilterPreset
import com.example.domain.model.VideoMaskPreset
import com.example.feature.editor.ActiveLayerTarget
import com.example.feature.editor.EditorToolTab
import com.example.feature.editor.EditorUiState
import java.io.File
import kotlin.math.roundToInt

private val EffectAmber = Color(0xFFF59E0B)
private val FilterMagenta = Color(0xFFEC4899)
private val MaskLime = Color(0xFF84CC16)
private val StickerBlue = Color(0xFF0EA5E9)
private val OverlayGreen = Color(0xFF10B981)
private val SfxOrange = Color(0xFFF97316)
private val VoiceTeal = Color(0xFF14B8A6)

@Composable
fun MultiTrackTimeline(
    uiState: EditorUiState,
    onSeek: (Long) -> Unit,
    onSelectVideoClip: (String) -> Unit,
    onDeleteVideoClip: (String) -> Unit,
    onSelectAudioClip: (String) -> Unit,
    onSelectTextLayer: (String) -> Unit,
    onSelectStickerLayer: (String) -> Unit,
    onSelectImageOverlay: (String) -> Unit,
    onSelectEffectForClip: (String) -> Unit,
    onSelectFilterForClip: (String) -> Unit,
    onDeleteFilterForClip: (String) -> Unit,
    onSelectMaskForClip: (String) -> Unit,
    onDeleteMaskForClip: (String) -> Unit,
    onTrimVideoClip: (Long, Long) -> Unit,
    onDragStartUndoSnapshot: () -> Unit,
    onMoveAudioClipBy: (String, Long) -> Unit,
    onResizeAudioDurationBy: (String, Long) -> Unit,
    onDeleteAudioClip: (String) -> Unit,
    onMoveTextLayerBy: (String, Long) -> Unit,
    onResizeTextDurationBy: (String, Long) -> Unit,
    onDeleteTextLayer: (String) -> Unit,
    onMoveStickerLayerBy: (String, Long) -> Unit,
    onResizeStickerDurationBy: (String, Long) -> Unit,
    onDeleteStickerLayer: (String) -> Unit,
    onMoveImageOverlayBy: (String, Long) -> Unit,
    onResizeImageOverlayDurationBy: (String, Long) -> Unit,
    onDeleteImageOverlay: (String) -> Unit,
    onMoveEffectOffsetBy: (String, Long) -> Unit,
    onResizeEffectDurationBy: (String, Long) -> Unit,
    onDeleteEffectForClip: (String) -> Unit,
    onOpenTransitionsForClip: (String) -> Unit,
    onClearTransitionForClip: (String) -> Unit = {},
    onAddVideoMedia: () -> Unit,
    onZoomChange: (Float) -> Unit,
    onToggleSnapping: () -> Unit,
    modifier: Modifier = Modifier
) {
    val layoutMetrics = TimelineRangeGuards.resolveTimelineLayout(
        totalDurationMs = uiState.totalDurationMillis,
        zoom = uiState.timelineZoom
    )
    val pxPerMs = layoutMetrics.pxPerMs
    val totalMs = layoutMetrics.totalMs
    val timelineWidthDp: Dp = layoutMetrics.widthDp.dp
    val hScrollState = rememberScrollState()
    val vScrollState = rememberScrollState()
    val density = LocalDensity.current
    val pxPerMsPx = with(density) { (pxPerMs).dp.toPx() }.coerceAtLeast(0.005f)

    // Strictly match the most recently selected/edited item via uiState.activeTarget
    val activeTargetChip: Triple<String, Color, () -> Unit>? = when (uiState.activeTarget) {
        ActiveLayerTarget.EFFECT -> {
            val clip = uiState.selectedVideoClip?.takeIf { it.effect.preset != VideoEffectPreset.NONE }
            clip?.let { Triple("FX: ${it.effect.preset.label}", EffectAmber) { onDeleteEffectForClip(it.id) } }
        }
        ActiveLayerTarget.FILTER -> {
            val clip = uiState.selectedVideoClip?.takeIf { it.filter.preset != VideoFilterPreset.NONE }
            clip?.let { Triple("FLT: ${it.filter.preset.label}", FilterMagenta) { onDeleteFilterForClip(it.id) } }
        }
        ActiveLayerTarget.MASK -> {
            val clip = uiState.selectedVideoClip?.takeIf { it.mask.preset != VideoMaskPreset.NONE }
            clip?.let { Triple("MSK: ${it.mask.preset.label}", MaskLime) { onDeleteMaskForClip(it.id) } }
        }
        ActiveLayerTarget.TEXT_LAYER -> {
            uiState.selectedTextLayer?.let { t ->
                Triple("TXT: ${t.text}", VioletFx) { onDeleteTextLayer(t.id) }
            }
        }
        ActiveLayerTarget.STICKER_LAYER -> {
            uiState.selectedStickerLayer?.let { s ->
                Triple("${s.emojiOrCode} ${s.label}", StickerBlue) { onDeleteStickerLayer(s.id) }
            }
        }
        ActiveLayerTarget.IMAGE_OVERLAY -> {
            uiState.selectedImageOverlay?.let { o ->
                Triple("OVL: ${o.displayName}", OverlayGreen) { onDeleteImageOverlay(o.id) }
            }
        }
        ActiveLayerTarget.AUDIO_CLIP -> {
            uiState.selectedAudioClip?.let { a ->
                val color = audioAccentColor(a)
                val tag = when {
                    a.isSoundEffect -> "SFX"
                    a.isVoiceover -> "MIC"
                    else -> "AUD"
                }
                Triple("$tag: ${a.displayName}", color) { onDeleteAudioClip(a.id) }
            }
        }
        ActiveLayerTarget.TRANSITION -> {
            val clip = uiState.selectedVideoClip?.takeIf { it.transitionOut.preset != TransitionPreset.NONE }
            clip?.let { Triple("TR: ${it.transitionOut.preset.label}", VioletFx) { onClearTransitionForClip(it.id) } }
        }
        ActiveLayerTarget.VIDEO_CLIP -> {
            uiState.selectedVideoClip?.let { clip ->
                Triple("VID: ${clip.displayName}", CyanElectric) { onDeleteVideoClip(clip.id) }
            }
        }
        ActiveLayerTarget.NONE -> null
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Zoom, Snapping & Exact Active Target Quick-Delete Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "${uiState.timeline.videoClips.size}V • ${uiState.timeline.textLayers.size}T • ${uiState.timeline.audioClips.size}A",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        color = if (uiState.snappingEnabled) CyanElectric.copy(alpha = 0.2f) else Color.Transparent,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(
                            1.dp,
                            if (uiState.snappingEnabled) CyanElectric else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onToggleSnapping)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.GridOn,
                                contentDescription = "Toggle snapping",
                                tint = if (uiState.snappingEnabled) CyanElectric else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = if (uiState.snappingEnabled) "Snap" else "Free",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (uiState.snappingEnabled) CyanElectric else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (activeTargetChip != null) {
                        val (label, accent, onDelete) = activeTargetChip
                        Surface(
                            color = accent.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, accent),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onDelete)
                                .testTag("timeline_quick_delete_layer_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 92.dp)
                                )
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Delete selected item",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "-",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onZoomChange(uiState.timelineZoom - 0.25f) }
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                    Text(
                        text = "${(uiState.timelineZoom * 100).toInt()}%",
                        style = MonoTimeStyle,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "+",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onZoomChange(uiState.timelineZoom + 0.25f) }
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(vScrollState)
                    .horizontalScroll(hScrollState)
                    .padding(horizontal = 16.dp)
            ) {
                val widthPx = with(density) { timelineWidthDp.toPx() }
                val offsets = uiState.timeline.clipStartOffsets()
                val textLanes = packNonOverlappingLanes(uiState.timeline.textLayers) {
                    it.startTimeMs to (it.startTimeMs + it.durationMs)
                }
                val stickerLanes = packNonOverlappingLanes(uiState.timeline.stickerLayers) {
                    it.startTimeMs to (it.startTimeMs + it.durationMs)
                }
                val overlayLanes = packNonOverlappingLanes(uiState.timeline.imageOverlays) {
                    it.startTimeMs to (it.startTimeMs + it.durationMs)
                }
                val audioLanes = packNonOverlappingLanes(uiState.timeline.audioClips) {
                    it.startTimeMs to (it.startTimeMs + it.effectiveDurationMs)
                }
                val effectItems = offsets.filter { (clip, _) -> clip.effect.preset != VideoEffectPreset.NONE }
                val filterItems = offsets.filter { (clip, _) -> clip.filter.preset != VideoFilterPreset.NONE }
                val maskItems = offsets.filter { (clip, _) -> clip.mask.preset != VideoMaskPreset.NONE }

                val laneSpacingCount = textLanes.size +
                    stickerLanes.size +
                    overlayLanes.size +
                    (if (effectItems.isNotEmpty()) 1 else 0) +
                    (if (filterItems.isNotEmpty()) 1 else 0) +
                    (if (maskItems.isNotEmpty()) 1 else 0) +
                    1 +
                    audioLanes.size.coerceAtLeast(1)
                val tracksHeightDp = 12.dp +
                    20.dp +
                    (27.dp * (textLanes.size + stickerLanes.size + overlayLanes.size)) +
                    (if (effectItems.isNotEmpty()) 26.dp else 0.dp) +
                    (if (filterItems.isNotEmpty()) 25.dp else 0.dp) +
                    (if (maskItems.isNotEmpty()) 26.dp else 0.dp) +
                    48.dp +
                    (28.dp * audioLanes.size.coerceAtLeast(1)) +
                    (5.dp * laneSpacingCount)

                Box(modifier = Modifier.width(timelineWidthDp).height(tracksHeightDp)) {
                    Column(
                        modifier = Modifier
                            .width(timelineWidthDp)
                            .padding(vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        // Time Ruler (tap or drag to scrub)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(20.dp)
                                .pointerInput(totalMs, widthPx) {
                                    detectTapGestures { offset ->
                                        if (widthPx > 0f) {
                                            val ms = ((offset.x / widthPx) * totalMs).toLong().coerceIn(0L, totalMs)
                                            onSeek(ms)
                                        }
                                    }
                                }
                                .pointerInput(totalMs, widthPx) {
                                    detectDragGestures { change, _ ->
                                        change.consume()
                                        if (widthPx > 0f) {
                                            val ms = ((change.position.x / widthPx) * totalMs).toLong().coerceIn(0L, totalMs)
                                            onSeek(ms)
                                        }
                                    }
                                }
                        ) {
                            val tickStepSec = layoutMetrics.tickStepSec
                            val labelStepSec = layoutMetrics.labelStepSec
                            val maxSec = layoutMetrics.maxSeconds
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                if (size.width <= 1f || size.height <= 1f) return@Canvas
                                for (sec in 0..maxSec step tickStepSec) {
                                    val x = (sec * 1000f * pxPerMs).dp.toPx().coerceAtMost(size.width)
                                    val major = sec % labelStepSec == 0
                                    drawLine(
                                        color = Color(0xFF64748B),
                                        start = Offset(x, if (major) 4f else 11f),
                                        end = Offset(x, size.height),
                                        strokeWidth = if (major) 2f else 1f
                                    )
                                }
                            }
                            for (sec in 0..maxSec step labelStepSec) {
                                val xDp = (sec * 1000f * pxPerMs).coerceAtMost(layoutMetrics.widthDp - 36f).dp
                                Text(
                                    text = TimeFormatter.formatDuration(sec * 1000L),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.offset(x = xDp + 3.dp)
                                )
                            }
                        }

                        // ================= ABOVE VIDEO: SEPARATE COLOR-CODED TRACKS =================

                        // A1. Text Layer Track(s) — Violet (#8B5CF6)
                        textLanes.forEach { lane ->
                            TimelineLaneContainer(accent = VioletFx, height = 27.dp) {
                                lane.forEach { textItem ->
                                    val xDp = (textItem.startTimeMs * pxPerMs).dp
                                    val wDp = (textItem.durationMs * pxPerMs).coerceAtLeast(64f).dp
                                    val selected = uiState.activeTarget == ActiveLayerTarget.TEXT_LAYER &&
                                        textItem.id == uiState.selectedTextId
                                    TimelineOverlayClipBox(
                                        xDp = xDp,
                                        wDp = wDp,
                                        accent = VioletFx,
                                        isSelected = selected,
                                        badgeText = "TXT",
                                        labelText = textItem.text,
                                        deleteTag = "timeline_delete_text_${textItem.id}",
                                        pxPerMsPx = pxPerMsPx,
                                        onSelect = { onSelectTextLayer(textItem.id) },
                                        onDragStart = {
                                            onSelectTextLayer(textItem.id)
                                            onDragStartUndoSnapshot()
                                        },
                                        onDragDeltaMs = { d -> onMoveTextLayerBy(textItem.id, d) },
                                        onResizeDeltaMs = { d -> onResizeTextDurationBy(textItem.id, d) },
                                        onDelete = { onDeleteTextLayer(textItem.id) }
                                    )
                                }
                            }
                        }

                        // A2. Sticker Track(s) — Sky Blue (#0EA5E9)
                        stickerLanes.forEach { lane ->
                            TimelineLaneContainer(accent = StickerBlue, height = 27.dp) {
                                lane.forEach { st ->
                                    val xDp = (st.startTimeMs * pxPerMs).dp
                                    val wDp = (st.durationMs * pxPerMs).coerceAtLeast(60f).dp
                                    val selected = uiState.activeTarget == ActiveLayerTarget.STICKER_LAYER &&
                                        st.id == uiState.selectedStickerId
                                    TimelineOverlayClipBox(
                                        xDp = xDp,
                                        wDp = wDp,
                                        accent = StickerBlue,
                                        isSelected = selected,
                                        badgeText = "STK",
                                        labelText = "${st.emojiOrCode} ${st.label}",
                                        deleteTag = "timeline_delete_sticker_${st.id}",
                                        pxPerMsPx = pxPerMsPx,
                                        onSelect = { onSelectStickerLayer(st.id) },
                                        onDragStart = {
                                            onSelectStickerLayer(st.id)
                                            onDragStartUndoSnapshot()
                                        },
                                        onDragDeltaMs = { d -> onMoveStickerLayerBy(st.id, d) },
                                        onResizeDeltaMs = { d -> onResizeStickerDurationBy(st.id, d) },
                                        onDelete = { onDeleteStickerLayer(st.id) }
                                    )
                                }
                            }
                        }

                        // A3. Image Overlay Track(s) — Emerald Green (#10B981)
                        overlayLanes.forEach { lane ->
                            TimelineLaneContainer(accent = OverlayGreen, height = 27.dp) {
                                lane.forEach { img ->
                                    val xDp = (img.startTimeMs * pxPerMs).dp
                                    val wDp = (img.durationMs * pxPerMs).coerceAtLeast(64f).dp
                                    val selected = uiState.activeTarget == ActiveLayerTarget.IMAGE_OVERLAY &&
                                        img.id == uiState.selectedImageOverlayId
                                    TimelineOverlayClipBox(
                                        xDp = xDp,
                                        wDp = wDp,
                                        accent = OverlayGreen,
                                        isSelected = selected,
                                        badgeText = "OVL",
                                        labelText = img.displayName,
                                        deleteTag = "timeline_delete_overlay_${img.id}",
                                        pxPerMsPx = pxPerMsPx,
                                        onSelect = { onSelectImageOverlay(img.id) },
                                        onDragStart = {
                                            onSelectImageOverlay(img.id)
                                            onDragStartUndoSnapshot()
                                        },
                                        onDragDeltaMs = { d -> onMoveImageOverlayBy(img.id, d) },
                                        onResizeDeltaMs = { d -> onResizeImageOverlayDurationBy(img.id, d) },
                                        onDelete = { onDeleteImageOverlay(img.id) }
                                    )
                                }
                            }
                        }

                        // A4. Video Effect Track — Amber Gold (#F59E0B)
                        if (effectItems.isNotEmpty()) {
                            TimelineLaneContainer(accent = EffectAmber, height = 26.dp) {
                                effectItems.forEach { (clip, clipStart) ->
                                    val fx = clip.effect
                                    val xDp = ((clipStart + fx.startOffsetMs) * pxPerMs).dp
                                    val wDp = (fx.durationMs * pxPerMs).coerceAtLeast(64f).dp
                                    val selected = clip.id == uiState.selectedVideoClipId &&
                                        uiState.activeTarget == ActiveLayerTarget.EFFECT
                                    Box(
                                        modifier = Modifier
                                            .offset(x = xDp)
                                            .width(wDp)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(EffectAmber.copy(alpha = if (selected) 0.45f else 0.25f))
                                            .border(
                                                width = if (selected) 1.5.dp else 1.dp,
                                                color = EffectAmber,
                                                shape = RoundedCornerShape(6.dp)
                                            )
                                            .pointerInput(clip.id, pxPerMsPx) {
                                                detectDragGestures(
                                                    onDragStart = {
                                                        onSelectEffectForClip(clip.id)
                                                        onDragStartUndoSnapshot()
                                                    },
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        if (pxPerMsPx > 0f) {
                                                            onMoveEffectOffsetBy(clip.id, (dragAmount.x / pxPerMsPx).toLong())
                                                        }
                                                    }
                                                )
                                            }
                                            .clickable { onSelectEffectForClip(clip.id) }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.CenterStart)
                                                .padding(start = 5.dp, end = 26.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.AutoFixHigh,
                                                contentDescription = null,
                                                tint = EffectAmber,
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Text(
                                                text = "FX: ${fx.preset.label}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeleteEffectForClip(clip.id) },
                                            modifier = Modifier
                                                .align(Alignment.CenterEnd)
                                                .padding(end = 10.dp)
                                                .size(18.dp)
                                                .testTag("timeline_delete_fx_${clip.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Delete ${fx.preset.label} effect",
                                                tint = Color.White,
                                                modifier = Modifier.size(11.dp)
                                            )
                                        }
                                        DurationResizeHandle(
                                            color = EffectAmber,
                                            onDragStart = onDragStartUndoSnapshot,
                                            onResizeDeltaMs = { delta -> onResizeEffectDurationBy(clip.id, delta) },
                                            pxPerMsPx = pxPerMsPx,
                                            modifier = Modifier.align(Alignment.CenterEnd)
                                        )
                                    }
                                }
                            }
                        }

                        // A5. Filter Track — Magenta Pink (#EC4899)
                        if (filterItems.isNotEmpty()) {
                            TimelineLaneContainer(accent = FilterMagenta, height = 25.dp) {
                                filterItems.forEach { (clip, clipStart) ->
                                    val xDp = (clipStart * pxPerMs).dp
                                    val wDp = (clip.effectiveDurationMs * pxPerMs).coerceAtLeast(62f).dp
                                    val selected = clip.id == uiState.selectedVideoClipId &&
                                        uiState.activeTarget == ActiveLayerTarget.FILTER
                                    Box(
                                        modifier = Modifier
                                            .offset(x = xDp)
                                            .width(wDp)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(FilterMagenta.copy(alpha = if (selected) 0.44f else 0.24f))
                                            .border(
                                                width = if (selected) 1.5.dp else 1.dp,
                                                color = FilterMagenta,
                                                shape = RoundedCornerShape(6.dp)
                                            )
                                            .clickable { onSelectFilterForClip(clip.id) }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.CenterStart)
                                                .padding(start = 5.dp, end = 22.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.FilterVintage,
                                                contentDescription = null,
                                                tint = FilterMagenta,
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Text(
                                                text = "FLT: ${clip.filter.preset.label}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeleteFilterForClip(clip.id) },
                                            modifier = Modifier
                                                .align(Alignment.CenterEnd)
                                                .padding(end = 2.dp)
                                                .size(18.dp)
                                                .testTag("timeline_delete_filter_${clip.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Clear ${clip.filter.preset.label} filter",
                                                tint = Color.White,
                                                modifier = Modifier.size(11.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // A6. Video Mask Track — Lime Green (#84CC16)
                        if (maskItems.isNotEmpty()) {
                            TimelineLaneContainer(accent = MaskLime, height = 26.dp) {
                                maskItems.forEach { (clip, clipStart) ->
                                    val xDp = (clipStart * pxPerMs).dp
                                    val wDp = (clip.effectiveDurationMs * pxPerMs).coerceAtLeast(66f).dp
                                    val selected = clip.id == uiState.selectedVideoClipId &&
                                        uiState.activeTarget == ActiveLayerTarget.MASK
                                    Box(
                                        modifier = Modifier
                                            .offset(x = xDp)
                                            .width(wDp)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(MaskLime.copy(alpha = if (selected) 0.44f else 0.24f))
                                            .border(
                                                width = if (selected) 1.5.dp else 1.dp,
                                                color = MaskLime,
                                                shape = RoundedCornerShape(6.dp)
                                            )
                                            .clickable { onSelectMaskForClip(clip.id) }
                                            .testTag("timeline_mask_layer_${clip.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.CenterStart)
                                                .padding(start = 5.dp, end = 24.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(MaskLime)
                                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                                            ) {
                                                Text(
                                                    text = "MSK",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontSize = 8.sp,
                                                        fontWeight = FontWeight.Bold
                                                    ),
                                                    color = Color.Black
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.Filled.CropFree,
                                                contentDescription = null,
                                                tint = MaskLime,
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Text(
                                                text = if (clip.mask.inverted) {
                                                    "${clip.mask.preset.label} (Inv)"
                                                } else {
                                                    clip.mask.preset.label
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeleteMaskForClip(clip.id) },
                                            modifier = Modifier
                                                .align(Alignment.CenterEnd)
                                                .padding(end = 2.dp)
                                                .size(18.dp)
                                                .testTag("timeline_delete_mask_${clip.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Clear ${clip.mask.preset.label} mask",
                                                tint = Color.White,
                                                modifier = Modifier.size(11.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // ================= CENTER: PRIMARY VIDEO TRACK (Cyan) =================
                        TimelineLaneContainer(accent = CyanElectric, height = 48.dp) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (offsets.isEmpty()) {
                                    Surface(
                                        onClick = onAddVideoMedia,
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.7f)),
                                        modifier = Modifier
                                            .width(180.dp)
                                            .fillMaxHeight()
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxSize(),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = null, tint = CyanElectric)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Add Video / Photo", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                } else {
                                    offsets.forEachIndexed { idx, (clip, _) ->
                                        VideoClipTimelineBlock(
                                            clip = clip,
                                            filmstrip = uiState.filmstrips[clip.id].orEmpty(),
                                            widthDp = (clip.effectiveDurationMs * pxPerMs).coerceAtLeast(54f).dp,
                                            isSelected = uiState.activeTarget == ActiveLayerTarget.VIDEO_CLIP &&
                                                clip.id == uiState.selectedVideoClipId,
                                            onSelect = { onSelectVideoClip(clip.id) },
                                            onDelete = { onDeleteVideoClip(clip.id) },
                                            onTrimStart = onDragStartUndoSnapshot,
                                            onTrimDelta = { deltaStart, deltaEnd ->
                                                onTrimVideoClip(
                                                    clip.trimStartMs + deltaStart,
                                                    clip.trimEndMs + deltaEnd
                                                )
                                            }
                                        )

                                        if (idx < offsets.lastIndex) {
                                            val hasTransition = clip.transitionOut.preset != TransitionPreset.NONE
                                            val isTransitionSelected = uiState.activeTarget == ActiveLayerTarget.TRANSITION &&
                                                clip.id == uiState.selectedVideoClipId
                                            Box(
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (hasTransition) VioletFx else MaterialTheme.colorScheme.surfaceContainerHigh
                                                    )
                                                    .border(
                                                        width = if (isTransitionSelected) 2.dp else 1.dp,
                                                        color = if (isTransitionSelected) CyanElectric else MaterialTheme.colorScheme.outline,
                                                        shape = CircleShape
                                                    )
                                                    .clickable { onOpenTransitionsForClip(clip.id) },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.CompareArrows,
                                                    contentDescription = "Transition",
                                                    tint = if (hasTransition) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                        }
                                    }
                                    IconButton(
                                        onClick = onAddVideoMedia,
                                        modifier = Modifier
                                            .padding(start = 6.dp)
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    ) {
                                        Icon(Icons.Filled.Add, contentDescription = "Add clip", tint = CyanElectric)
                                    }
                                }
                            }
                        }

                        // ================= BELOW VIDEO: AUDIO / SFX / VOICEOVER LANES =================
                        if (audioLanes.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(CoralStudio.copy(alpha = 0.08f))
                                    .border(1.dp, CoralStudio.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = "Audio track — open Audio tool to add music, SFX, or voiceover",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            audioLanes.forEach { lane ->
                                val laneAccent = lane.firstOrNull()?.let { audioAccentColor(it) } ?: CoralStudio
                                TimelineLaneContainer(accent = laneAccent, height = 28.dp) {
                                    lane.forEach { audio ->
                                        val xDp = (audio.startTimeMs * pxPerMs).dp
                                        val wDp = (audio.effectiveDurationMs * pxPerMs).coerceAtLeast(56f).dp
                                        AudioClipTimelineBlock(
                                            clip = audio,
                                            widthDp = wDp,
                                            isSelected = uiState.activeTarget == ActiveLayerTarget.AUDIO_CLIP &&
                                                audio.id == uiState.selectedAudioClipId,
                                            pxPerMsPx = pxPerMsPx,
                                            onClick = { onSelectAudioClip(audio.id) },
                                            onDragMoveMs = { dragPx ->
                                                onMoveAudioClipBy(audio.id, (dragPx / pxPerMsPx).toLong())
                                            },
                                            onResizeDurationMs = { deltaMs ->
                                                onResizeAudioDurationBy(audio.id, deltaMs)
                                            },
                                            onDelete = { onDeleteAudioClip(audio.id) },
                                            onDragStart = {
                                                onSelectAudioClip(audio.id)
                                                onDragStartUndoSnapshot()
                                            },
                                            modifier = Modifier.offset(x = xDp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Playhead vertical needle across all tracks
                    val playheadX = (uiState.playheadMillis * pxPerMs)
                        .let { if (it.isFinite()) it else 0f }
                        .coerceIn(0f, layoutMetrics.widthDp)
                    val playheadDp = playheadX.dp
                    Box(
                        modifier = Modifier
                            .offset(x = playheadDp - 1.dp)
                            .width(2.dp)
                            .height(tracksHeightDp)
                            .background(CyanElectric)
                    )
                    Box(
                        modifier = Modifier
                            .offset { IntOffset((with(density) { playheadDp.toPx() } - 8f).roundToInt(), 0) }
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(CyanElectric)
                    )
                }
            }
        }
    }
}

private fun audioAccentColor(clip: AudioClipItem): Color = when {
    clip.isSoundEffect -> SfxOrange
    clip.isVoiceover -> VoiceTeal
    else -> CoralStudio
}

private fun <T> packNonOverlappingLanes(
    items: List<T>,
    rangeProvider: (T) -> Pair<Long, Long>
): List<List<T>> {
    if (items.isEmpty()) return emptyList()
    val sorted = items.sortedBy { rangeProvider(it).first }
    val lanes = mutableListOf<MutableList<T>>()
    val laneEnds = mutableListOf<Long>()
    sorted.forEach { item ->
        val (start, end) = rangeProvider(item)
        val safeEnd = maxOf(start + 250L, end)
        val targetIdx = laneEnds.indexOfFirst { it <= start }
        if (targetIdx >= 0) {
            lanes[targetIdx].add(item)
            laneEnds[targetIdx] = safeEnd
        } else {
            lanes.add(mutableListOf(item))
            laneEnds.add(safeEnd)
        }
    }
    return lanes
}

@Composable
private fun TimelineLaneContainer(
    accent: Color,
    height: Dp,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(6.dp))
            .background(accent.copy(alpha = 0.08f))
    ) {
        content()
    }
}

@Composable
private fun TimelineOverlayClipBox(
    xDp: Dp,
    wDp: Dp,
    accent: Color,
    isSelected: Boolean,
    badgeText: String,
    labelText: String,
    deleteTag: String,
    pxPerMsPx: Float,
    onSelect: () -> Unit,
    onDragStart: () -> Unit,
    onDragDeltaMs: (Long) -> Unit,
    onResizeDeltaMs: (Long) -> Unit,
    onDelete: () -> Unit
) {
    Box(
        modifier = Modifier
            .offset(x = xDp)
            .width(wDp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(6.dp))
            .background(accent.copy(alpha = if (isSelected) 0.45f else 0.25f))
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = accent,
                shape = RoundedCornerShape(6.dp)
            )
            .pointerInput(deleteTag, pxPerMsPx) {
                detectDragGestures(
                    onDragStart = { onDragStart() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        if (pxPerMsPx > 0f) {
                            onDragDeltaMs((dragAmount.x / pxPerMsPx).toLong())
                        }
                    }
                )
            }
            .clickable(onClick = onSelect)
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 5.dp, end = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(accent)
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold),
                    color = Color.Black
                )
            }
            Text(
                text = labelText,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(
            onClick = onDelete,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 10.dp)
                .size(18.dp)
                .testTag(deleteTag)
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Delete $labelText",
                tint = Color.White,
                modifier = Modifier.size(11.dp)
            )
        }
        DurationResizeHandle(
            color = accent,
            onDragStart = onDragStart,
            onResizeDeltaMs = onResizeDeltaMs,
            pxPerMsPx = pxPerMsPx,
            modifier = Modifier.align(Alignment.CenterEnd)
        )
    }
}

@Composable
private fun DurationResizeHandle(
    color: Color,
    onDragStart: () -> Unit,
    onResizeDeltaMs: (Long) -> Unit,
    pxPerMsPx: Float,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .width(10.dp)
            .fillMaxHeight()
            .background(color)
            .pointerInput(pxPerMsPx) {
                detectDragGestures(
                    onDragStart = { onDragStart() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        if (pxPerMsPx > 0f) {
                            onResizeDeltaMs((dragAmount.x / pxPerMsPx).toLong())
                        }
                    }
                )
            }
    )
}

@Composable
private fun VideoClipTimelineBlock(
    clip: VideoClipItem,
    filmstrip: List<String>,
    widthDp: Dp,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
    onTrimStart: () -> Unit,
    onTrimDelta: (Long, Long) -> Unit
) {
    Box(
        modifier = Modifier
            .width(widthDp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) CyanElectric else MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onSelect)
    ) {
        if (filmstrip.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxSize()) {
                filmstrip.forEach { path ->
                    AsyncImage(
                        model = File(path),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        } else if (!clip.thumbnailPath.isNullOrBlank()) {
            AsyncImage(
                model = File(clip.thumbnailPath),
                contentDescription = clip.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = if (isSelected) 14.dp else 4.dp, top = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (clip.isReversed) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(CyanElectric)
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = "REV",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold),
                        color = Color.Black
                    )
                }
            }
            if (clip.mask.preset != VideoMaskPreset.NONE) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaskLime)
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = "MSK",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold),
                        color = Color.Black
                    )
                }
            }
        }

        if (isSelected) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 13.dp, top = 2.dp)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(Color(0xCCDC2626))
                    .testTag("timeline_delete_video_${clip.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Delete ${clip.displayName}",
                    tint = Color.White,
                    modifier = Modifier.size(11.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .background(Color(0xAA0B0D14))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (clip.isMuted) {
                    Icon(
                        imageVector = Icons.Filled.VolumeOff,
                        contentDescription = "Muted",
                        tint = CoralStudio,
                        modifier = Modifier.size(11.dp)
                    )
                }
                if (clip.keyframes.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Filled.Diamond,
                        contentDescription = "Keyframes",
                        tint = EffectAmber,
                        modifier = Modifier.size(10.dp)
                    )
                }
                Text(
                    text = TimeFormatter.formatDuration(clip.effectiveDurationMs),
                    style = MonoTimeStyle.copy(fontSize = 10.sp),
                    color = Color.White,
                    maxLines = 1
                )
            }
        }

        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(12.dp)
                    .fillMaxHeight()
                    .background(CyanElectric)
                    .pointerInput(clip.id) {
                        detectDragGestures(
                            onDragStart = { onTrimStart() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val deltaMs = (dragAmount.x * 18f).toLong()
                                onTrimDelta(deltaMs, 0L)
                            }
                        )
                    }
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(12.dp)
                    .fillMaxHeight()
                    .background(CyanElectric)
                    .pointerInput(clip.id) {
                        detectDragGestures(
                            onDragStart = { onTrimStart() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val deltaMs = (dragAmount.x * 18f).toLong()
                                onTrimDelta(0L, deltaMs)
                            }
                        )
                    }
            )
        }
    }
}

@Composable
private fun AudioClipTimelineBlock(
    clip: AudioClipItem,
    widthDp: Dp,
    isSelected: Boolean,
    pxPerMsPx: Float,
    onClick: () -> Unit,
    onDragStart: () -> Unit,
    onDragMoveMs: (Float) -> Unit,
    onResizeDurationMs: (Long) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = audioAccentColor(clip)
    Box(
        modifier = modifier
            .width(widthDp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(6.dp))
            .background(accent.copy(alpha = if (isSelected) 0.38f else 0.2f))
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = accent,
                shape = RoundedCornerShape(6.dp)
            )
            .pointerInput(clip.id) {
                detectDragGestures(
                    onDragStart = { onDragStart() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        onDragMoveMs(dragAmount.x)
                    }
                )
            }
            .clickable(onClick = onClick)
    ) {
        val peaks = clip.waveformPeaks.ifEmpty { List(24) { 0.4f } }
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            if (size.width <= 1f || size.height <= 1f) return@Canvas
            val barWidth = (size.width / peaks.size).coerceAtLeast(2f)
            peaks.forEachIndexed { idx, amp ->
                val x = idx * barWidth + barWidth * 0.5f
                val h = (size.height * amp.coerceIn(0.15f, 1f))
                drawLine(
                    color = accent.copy(alpha = if (clip.isMuted) 0.3f else 0.85f),
                    start = Offset(x, (size.height - h) / 2f),
                    end = Offset(x, (size.height + h) / 2f),
                    strokeWidth = (barWidth * 0.55f).coerceIn(1.5f, 5f)
                )
            }
        }
        val tag = when {
            clip.isSoundEffect -> "SFX: "
            clip.isVoiceover -> "MIC: "
            else -> "AUD: "
        }
        Text(
            text = "$tag${clip.displayName}",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 6.dp, end = 28.dp, top = 2.dp)
        )
        IconButton(
            onClick = onDelete,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 10.dp)
                .size(18.dp)
                .testTag("timeline_delete_audio_${clip.id}")
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Delete ${clip.displayName}",
                tint = Color.White,
                modifier = Modifier.size(11.dp)
            )
        }
        if (isSelected) {
            DurationResizeHandle(
                color = accent,
                onDragStart = onDragStart,
                onResizeDeltaMs = onResizeDurationMs,
                pxPerMsPx = pxPerMsPx,
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }
    }
}
