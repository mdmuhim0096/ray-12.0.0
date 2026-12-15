package com.example.feature.filters

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.AdjustmentSettings
import com.example.domain.model.VideoClipItem
import com.example.domain.model.VideoFilterPreset
import com.example.feature.editor.VisualFilterTile

private enum class AdjustParam(val label: String, val isBipolar: Boolean) {
    BRIGHTNESS("Brightness", true),
    CONTRAST("Contrast", true),
    SATURATION("Saturation", true),
    EXPOSURE("Exposure", true),
    TEMPERATURE("Temperature", true),
    TINT("Tint", true),
    HIGHLIGHTS("Highlights", true),
    SHADOWS("Shadows", true),
    SHARPEN("Sharpen", false),
    FADE("Fade", false),
    VIGNETTE("Vignette", false)
}

@Composable
fun FiltersPanel(
    selectedClip: VideoClipItem?,
    onSelectFilter: (VideoFilterPreset, Float) -> Unit,
    useGrid: Boolean = true
) {
    if (selectedClip == null) {
        Text(
            text = "Select a video or image clip to apply filters.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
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
                    .heightIn(min = 180.dp, max = 320.dp)
            ) {
                items(VideoFilterPreset.entries, key = { it.name }) { preset ->
                    VisualFilterTile(
                        preset = preset,
                        isSelected = selectedClip.filter.preset == preset,
                        fillWidth = true,
                        onClick = { onSelectFilter(preset, selectedClip.filter.intensity) }
                    )
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(VideoFilterPreset.entries) { preset ->
                    VisualFilterTile(
                        preset = preset,
                        isSelected = selectedClip.filter.preset == preset,
                        onClick = { onSelectFilter(preset, selectedClip.filter.intensity) }
                    )
                }
            }
        }

        if (selectedClip.filter.preset != VideoFilterPreset.NONE) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Intensity",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
                Slider(
                    value = selectedClip.filter.intensity.coerceIn(0f, 1f),
                    onValueChange = { onSelectFilter(selectedClip.filter.preset, it) },
                    valueRange = 0f..1f,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${(selectedClip.filter.intensity * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    softWrap = false
                )
                IconButton(
                    onClick = { onSelectFilter(VideoFilterPreset.NONE, 1f) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("delete_filter_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Clear filter",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
fun AdjustmentsPanel(
    selectedClip: VideoClipItem?,
    onUpdateAdjustments: ((AdjustmentSettings) -> AdjustmentSettings) -> Unit,
    onReset: () -> Unit
) {
    if (selectedClip == null) {
        Text(
            text = "Select a clip to adjust color and lighting.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
        return
    }

    var activeParam by remember { mutableStateOf(AdjustParam.BRIGHTNESS) }
    val adj = selectedClip.adjustments

    val currentValue = when (activeParam) {
        AdjustParam.BRIGHTNESS -> adj.brightness
        AdjustParam.CONTRAST -> adj.contrast
        AdjustParam.SATURATION -> adj.saturation
        AdjustParam.EXPOSURE -> adj.exposure
        AdjustParam.TEMPERATURE -> adj.temperature
        AdjustParam.TINT -> adj.tint
        AdjustParam.HIGHLIGHTS -> adj.highlights
        AdjustParam.SHADOWS -> adj.shadows
        AdjustParam.SHARPEN -> adj.sharpen
        AdjustParam.FADE -> adj.fade
        AdjustParam.VIGNETTE -> adj.vignette
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(AdjustParam.entries) { param ->
                FilterChip(
                    selected = activeParam == param,
                    onClick = { activeParam = param },
                    label = { Text(param.label, maxLines = 1, softWrap = false) }
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "${(currentValue * 100).toInt()}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false
            )
            val adjRange = if (activeParam.isBipolar) -1f..1f else 0f..1f
            Slider(
                value = currentValue.coerceIn(adjRange.start, adjRange.endInclusive),
                onValueChange = { v ->
                    onUpdateAdjustments { old ->
                        when (activeParam) {
                            AdjustParam.BRIGHTNESS -> old.copy(brightness = v)
                            AdjustParam.CONTRAST -> old.copy(contrast = v)
                            AdjustParam.SATURATION -> old.copy(saturation = v)
                            AdjustParam.EXPOSURE -> old.copy(exposure = v)
                            AdjustParam.TEMPERATURE -> old.copy(temperature = v)
                            AdjustParam.TINT -> old.copy(tint = v)
                            AdjustParam.HIGHLIGHTS -> old.copy(highlights = v)
                            AdjustParam.SHADOWS -> old.copy(shadows = v)
                            AdjustParam.SHARPEN -> old.copy(sharpen = v)
                            AdjustParam.FADE -> old.copy(fade = v)
                            AdjustParam.VIGNETTE -> old.copy(vignette = v)
                        }
                    }
                },
                valueRange = adjRange,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onReset) {
                Text("Reset", maxLines = 1, softWrap = false)
            }
        }
    }
}
