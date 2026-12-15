package com.example.feature.effects

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.util.TimeFormatter
import com.example.domain.model.TimelineRangeGuards
import com.example.domain.model.VideoClipItem
import com.example.domain.model.VideoEffectPreset
import com.example.feature.editor.VisualEffectTile

@Composable
fun EffectsPanel(
    selectedClip: VideoClipItem?,
    onSetEffect: (VideoEffectPreset, Float, Long, Long?) -> Unit,
    onDeleteEffect: () -> Unit,
    onPreviewEffect: () -> Unit = {},
    useGrid: Boolean = true
) {
    if (selectedClip == null) {
        Text(
            text = "Select a clip to apply visual effects.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
        return
    }

    val fx = selectedClip.effect
    val clipDur = selectedClip.effectiveDurationMs.coerceAtLeast(500L)
    val bounds = TimelineRangeGuards.resolveEffectBounds(
        clipDurationMs = clipDur,
        requestedStartMs = fx.startOffsetMs,
        requestedDurationMs = fx.durationMs
    )
    val startMs = bounds.startMs
    val endMs = bounds.endMs
    val maxEffectEnd = bounds.maxEndMs

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (useGrid) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 84.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 290.dp)
            ) {
                items(VideoEffectPreset.entries, key = { it.name }) { preset ->
                    VisualEffectTile(
                        preset = preset,
                        isSelected = fx.preset == preset,
                        fillWidth = true,
                        onClick = {
                            if (preset == VideoEffectPreset.NONE) {
                                onDeleteEffect()
                            } else {
                                onSetEffect(preset, fx.intensity, bounds.durationMs, startMs)
                            }
                        }
                    )
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(VideoEffectPreset.entries) { preset ->
                    VisualEffectTile(
                        preset = preset,
                        isSelected = fx.preset == preset,
                        onClick = {
                            if (preset == VideoEffectPreset.NONE) {
                                onDeleteEffect()
                            } else {
                                onSetEffect(preset, fx.intensity, bounds.durationMs, startMs)
                            }
                        }
                    )
                }
            }
        }

        if (fx.preset != VideoEffectPreset.NONE) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Power",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.widthIn(min = 48.dp)
                )
                Slider(
                    value = fx.intensity.coerceIn(0.1f, 1f),
                    onValueChange = { onSetEffect(fx.preset, it, bounds.durationMs, startMs) },
                    valueRange = 0.1f..1f,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = onPreviewEffect,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("effect_inline_preview_button")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Play", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                }
                IconButton(
                    onClick = onDeleteEffect,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("delete_effect_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete effect",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Start ${TimeFormatter.formatDuration(startMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.widthIn(min = 66.dp)
                )
                val startRangeMax = bounds.maxStartMs.toFloat().coerceAtLeast(100f)
                Slider(
                    value = startMs.toFloat().coerceIn(0f, startRangeMax),
                    onValueChange = { s ->
                        val nextStart = s.toLong().coerceIn(0L, bounds.maxStartMs)
                        val nextDur = (endMs - nextStart).coerceAtLeast(300L)
                        onSetEffect(fx.preset, fx.intensity, nextDur, nextStart)
                    },
                    valueRange = 0f..startRangeMax,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "End ${TimeFormatter.formatDuration(endMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.widthIn(min = 62.dp)
                )
                IconButton(
                    onClick = {
                        onSetEffect(
                            fx.preset,
                            fx.intensity,
                            (bounds.durationMs - 500L).coerceAtLeast(300L),
                            startMs
                        )
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("effect_duration_decrease_button")
                ) {
                    Icon(Icons.Filled.Remove, contentDescription = "Decrease effect duration")
                }
                val endMinF = bounds.minEndMs.toFloat()
                val endMaxF = bounds.maxEndMs.toFloat().coerceAtLeast(endMinF + 100f)
                Slider(
                    value = endMs.toFloat().coerceIn(endMinF, endMaxF),
                    onValueChange = { e ->
                        val nextEnd = e.toLong().coerceIn(bounds.minEndMs, maxEffectEnd)
                        onSetEffect(fx.preset, fx.intensity, (nextEnd - startMs).coerceAtLeast(300L), startMs)
                    },
                    valueRange = endMinF..endMaxF,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        onSetEffect(
                            fx.preset,
                            fx.intensity,
                            (bounds.durationMs + 500L).coerceAtMost((maxEffectEnd - startMs).coerceAtLeast(300L)),
                            startMs
                        )
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("effect_duration_increase_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Increase effect duration")
                }
            }
        }
    }
}
