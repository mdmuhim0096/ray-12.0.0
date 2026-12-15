package com.example.feature.mask

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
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
import com.example.domain.model.MaskCategory
import com.example.domain.model.MaskSettings
import com.example.domain.model.VideoClipItem
import com.example.domain.model.VideoMaskPreset
import java.util.Locale

private enum class MaskControlTab(val label: String) {
    SIZE_FEATHER("Size & Feather"),
    POSITION_ROTATE("Pos & Rotate"),
    INTENSITY_RADIUS("Corner & Strength")
}

@Composable
fun MaskPanel(
    selectedClip: VideoClipItem?,
    onSelectMask: (VideoMaskPreset) -> Unit,
    onUpdateMask: ((MaskSettings) -> MaskSettings) -> Unit,
    onResetMask: () -> Unit,
    useGrid: Boolean = true
) {
    if (selectedClip == null) {
        Text(
            text = "Select a video or photo clip to apply a mask.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
        return
    }

    var selectedCategory by remember { mutableStateOf(MaskCategory.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var activeControlTab by remember { mutableStateOf(MaskControlTab.SIZE_FEATHER) }

    val filteredMasks = remember(selectedCategory, searchQuery) {
        val q = searchQuery.trim()
        VideoMaskPreset.entries.filter { preset ->
            val matchesCat = when (selectedCategory) {
                MaskCategory.ALL -> true
                else -> preset == VideoMaskPreset.NONE || preset.category == selectedCategory
            }
            val matchesQuery = q.isEmpty() || preset.label.contains(q, ignoreCase = true)
            matchesCat && matchesQuery
        }
    }

    val mask = selectedClip.mask
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        "Search masks (${VideoMaskPreset.entries.size - 1})",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Filled.Clear, contentDescription = "Clear mask search", modifier = Modifier.size(14.dp))
                        }
                    }
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("mask_search_field")
            )

            if (mask.preset != VideoMaskPreset.NONE) {
                IconButton(
                    onClick = { onUpdateMask { it.copy(inverted = !it.inverted) } },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("mask_invert_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Flip,
                        contentDescription = "Invert mask",
                        tint = if (mask.inverted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onResetMask,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("mask_delete_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Remove mask",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(MaskCategory.entries) { category ->
                FilterChip(
                    selected = selectedCategory == category,
                    onClick = { selectedCategory = category },
                    label = {
                        Text(
                            text = category.label,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    modifier = Modifier.testTag("mask_cat_${category.name}")
                )
            }
        }

        if (useGrid) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 84.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 170.dp, max = 270.dp)
            ) {
                items(filteredMasks, key = { it.name }) { preset ->
                    VisualMaskTile(
                        preset = preset,
                        isSelected = mask.preset == preset,
                        fillWidth = true,
                        onClick = { onSelectMask(preset) }
                    )
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredMasks, key = { it.name }) { preset ->
                    VisualMaskTile(
                        preset = preset,
                        isSelected = mask.preset == preset,
                        onClick = { onSelectMask(preset) }
                    )
                }
            }
        }

        if (mask.preset != VideoMaskPreset.NONE) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(MaskControlTab.entries) { tab ->
                    FilterChip(
                        selected = activeControlTab == tab,
                        onClick = { activeControlTab = tab },
                        label = {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        modifier = Modifier.testTag("mask_ctrl_${tab.name}")
                    )
                }
                item {
                    FilterChip(
                        selected = mask.animateMotion,
                        onClick = { onUpdateMask { it.copy(animateMotion = !it.animateMotion) } },
                        leadingIcon = {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                        },
                        label = {
                            Text(
                                text = "Anim",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        modifier = Modifier.testTag("mask_animate_chip")
                    )
                }
            }

            when (activeControlTab) {
                MaskControlTab.SIZE_FEATHER -> {
                    MaskSliderRow(
                        label = "Size ${(mask.scaleX * 100).toInt()}%",
                        value = mask.scaleX,
                        range = 0.15f..1.8f,
                        testTag = "mask_size_slider",
                        onValueChange = { s -> onUpdateMask { it.copy(scaleX = s, scaleY = s) } }
                    )
                    MaskSliderRow(
                        label = "Feather ${(mask.feather * 100).toInt()}%",
                        value = mask.feather,
                        range = 0f..0.6f,
                        testTag = "mask_feather_slider",
                        onValueChange = { f -> onUpdateMask { it.copy(feather = f) } }
                    )
                }
                MaskControlTab.POSITION_ROTATE -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Drag guide on video or rotate below",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                onUpdateMask {
                                    it.copy(centerX = 0.5f, centerY = 0.5f, rotationDeg = 0f)
                                }
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Center mask", modifier = Modifier.size(18.dp))
                        }
                    }
                    MaskSliderRow(
                        label = "Rotate ${mask.rotationDeg.toInt()}°",
                        value = mask.rotationDeg,
                        range = -180f..180f,
                        testTag = "mask_rotate_slider",
                        onValueChange = { deg -> onUpdateMask { it.copy(rotationDeg = deg) } }
                    )
                }
                MaskControlTab.INTENSITY_RADIUS -> {
                    MaskSliderRow(
                        label = "Corner ${(mask.cornerRadius * 100).toInt()}%",
                        value = mask.cornerRadius,
                        range = 0f..0.48f,
                        testTag = "mask_corner_slider",
                        onValueChange = { r -> onUpdateMask { it.copy(cornerRadius = r) } }
                    )
                    MaskSliderRow(
                        label = "Strength ${String.format(Locale.US, "%d%%", (mask.intensity * 100).toInt())}",
                        value = mask.intensity,
                        range = 0.1f..1f,
                        testTag = "mask_intensity_slider",
                        onValueChange = { v -> onUpdateMask { it.copy(intensity = v) } }
                    )
                }
            }
        }
    }
}

@Composable
private fun MaskSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    testTag: String,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.widthIn(min = 84.dp)
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier
                .weight(1f)
                .testTag(testTag)
        )
    }
}
