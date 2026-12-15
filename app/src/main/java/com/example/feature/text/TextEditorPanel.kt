package com.example.feature.text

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.util.TimeFormatter
import com.example.domain.model.TextAlignOption
import com.example.domain.model.TextAnimationType
import com.example.domain.model.TextFontOption
import com.example.domain.model.TextOverlayItem
import com.example.feature.editor.LayerAnimationControlsPanel
import com.example.feature.editor.VisualTextAnimationTile

private enum class TextSubTab(val label: String) {
    STYLE("Style"),
    SIZE("Size & Dur"),
    FONT("Font"),
    ANIMATION("Anim"),
    SPACING("Spacing"),
    TRANSFORM("Transform")
}

@Composable
fun TextEditorPanel(
    textLayers: List<TextOverlayItem>,
    selectedText: TextOverlayItem?,
    onSelectText: (String?) -> Unit,
    onAddText: (String) -> Unit,
    onUpdateText: ((TextOverlayItem) -> TextOverlayItem) -> Unit,
    onDeleteText: () -> Unit,
    onDeleteTextById: (String) -> Unit,
    onPreviewLayerAnimation: (Long, Long, Long, String) -> Unit = { _, _, _, _ -> },
    useGrid: Boolean = true
) {
    var showEditDialog by remember { mutableStateOf(false) }
    var subTab by remember { mutableStateOf(TextSubTab.STYLE) }

    if (showEditDialog) {
        var draft by remember(selectedText?.id) {
            mutableStateOf(selectedText?.text ?: "Ray Studio")
        }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text(if (selectedText == null) "Add Text" else "Edit Text") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("Text Content") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEditDialog = false
                        if (selectedText == null) {
                            onAddText(draft.ifBlank { "Ray Title" })
                        } else {
                            onUpdateText { it.copy(text = draft.ifBlank { it.text }) }
                        }
                    }
                ) { Text("Apply", maxLines = 1, softWrap = false) }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("Cancel", maxLines = 1, softWrap = false) }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    FilledTonalButton(
                        onClick = { onAddText("New Title") },
                        modifier = Modifier.testTag("text_add_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Text", maxLines = 1, softWrap = false)
                    }
                }
                if (textLayers.isNotEmpty()) {
                    items(textLayers, key = { it.id }) { layer ->
                        FilterChip(
                            selected = layer.id == selectedText?.id,
                            onClick = { onSelectText(layer.id) },
                            label = {
                                Text(
                                    text = layer.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = { onDeleteTextById(layer.id) },
                                    modifier = Modifier
                                        .size(22.dp)
                                        .testTag("delete_text_chip_${layer.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Delete ${layer.text}",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        )
                    }
                }
                if (selectedText != null) {
                    item {
                        FilledTonalButton(onClick = { showEditDialog = true }) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Edit", maxLines = 1, softWrap = false)
                        }
                    }
                    items(TextSubTab.entries) { tab ->
                        FilterChip(
                            selected = subTab == tab,
                            onClick = { subTab = tab },
                            label = { Text(tab.label, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }
            if (selectedText != null) {
                IconButton(
                    onClick = onDeleteText,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("delete_text_button")
                ) {
                    Icon(
                        Icons.Filled.DeleteOutline,
                        contentDescription = "Delete text",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        if (selectedText != null) {
            when (subTab) {
                TextSubTab.STYLE -> {
                    val palette = listOf(
                        0xFFFFFFFFL, 0xFF000000L, 0xFF22D3EEL, 0xFFFF5A6EL,
                        0xFFFACC15L, 0xFFA78BFAL, 0xFF10B981L
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items(palette) { argb ->
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb.toInt()))
                                        .border(
                                            width = if (selectedText.colorArgb == argb) 2.5.dp else 1.dp,
                                            color = if (selectedText.colorArgb == argb) MaterialTheme.colorScheme.primary else Color.Gray,
                                            shape = CircleShape
                                        )
                                        .clickable { onUpdateText { it.copy(colorArgb = argb) } }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = selectedText.isBold,
                                    onClick = { onUpdateText { it.copy(isBold = !it.isBold) } },
                                    label = { Icon(Icons.Filled.FormatBold, contentDescription = "Bold") }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = selectedText.isItalic,
                                    onClick = { onUpdateText { it.copy(isItalic = !it.isItalic) } },
                                    label = { Icon(Icons.Filled.FormatItalic, contentDescription = "Italic") }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = selectedText.hasShadow,
                                    onClick = { onUpdateText { it.copy(hasShadow = !it.hasShadow) } },
                                    label = { Text("Shadow", maxLines = 1, softWrap = false) }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = selectedText.backgroundAlpha > 0.1f,
                                    onClick = {
                                        onUpdateText {
                                            if (it.backgroundAlpha > 0.1f) {
                                                it.copy(backgroundAlpha = 0f)
                                            } else {
                                                it.copy(backgroundColorArgb = 0xFF0B0D14L, backgroundAlpha = 0.72f)
                                            }
                                        }
                                    },
                                    label = { Text("Bg Box", maxLines = 1, softWrap = false) }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = selectedText.outlineWidth > 0.5f,
                                    onClick = {
                                        onUpdateText {
                                            it.copy(outlineWidth = if (it.outlineWidth > 0.5f) 0f else 3f)
                                        }
                                    },
                                    label = { Text("Outline", maxLines = 1, softWrap = false) }
                                )
                            }
                        }

                        TextSizeControlRow(
                            fontSizeSp = selectedText.fontSizeSp,
                            onChangeSize = { nextSp ->
                                onUpdateText { it.copy(fontSizeSp = nextSp.coerceIn(12f, 96f)) }
                            }
                        )
                    }
                }

                TextSubTab.SIZE -> {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextSizeControlRow(
                            fontSizeSp = selectedText.fontSizeSp,
                            onChangeSize = { nextSp ->
                                onUpdateText { it.copy(fontSizeSp = nextSp.coerceIn(12f, 96f)) }
                            }
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Scale ${String.format(java.util.Locale.US, "%.1fx", selectedText.scale)}",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false
                            )
                            Slider(
                                value = selectedText.scale.coerceIn(0.4f, 2.5f),
                                onValueChange = { sc -> onUpdateText { it.copy(scale = sc) } },
                                valueRange = 0.4f..2.5f,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Dur ${TimeFormatter.formatDuration(selectedText.durationMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            IconButton(
                                onClick = {
                                    onUpdateText { it.copy(durationMs = (it.durationMs - 500L).coerceAtLeast(300L)) }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("text_duration_decrease_button")
                            ) {
                                Icon(Icons.Filled.Remove, contentDescription = "Decrease text duration")
                            }
                            IconButton(
                                onClick = {
                                    onUpdateText { it.copy(durationMs = (it.durationMs + 500L).coerceAtMost(60_000L)) }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("text_duration_increase_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Increase text duration")
                            }
                        }
                    }
                }

                TextSubTab.FONT -> {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(TextFontOption.entries) { font ->
                            FilterChip(
                                selected = selectedText.fontOption == font,
                                onClick = { onUpdateText { it.copy(fontOption = font) } },
                                label = { Text(font.label, maxLines = 1, softWrap = false) }
                            )
                        }
                        items(TextAlignOption.entries) { align ->
                            val icon = when (align) {
                                TextAlignOption.LEFT -> Icons.AutoMirrored.Filled.FormatAlignLeft
                                TextAlignOption.CENTER -> Icons.Filled.FormatAlignCenter
                                TextAlignOption.RIGHT -> Icons.AutoMirrored.Filled.FormatAlignRight
                            }
                            FilterChip(
                                selected = selectedText.alignment == align,
                                onClick = { onUpdateText { it.copy(alignment = align) } },
                                label = { Icon(icon, contentDescription = align.label) }
                            )
                        }
                    }
                }

                TextSubTab.ANIMATION -> {
                    LayerAnimationControlsPanel(
                        settings = selectedText.layerAnimation,
                        maxDurationMs = selectedText.durationMs,
                        onUpdate = { next -> onUpdateText { it.copy(layerAnimation = next) } },
                        onPreviewPhase = { phase ->
                            onPreviewLayerAnimation(
                                selectedText.startTimeMs,
                                selectedText.durationMs,
                                selectedText.layerAnimation.outDurationMs,
                                phase
                            )
                        },
                        useGrid = useGrid,
                        wordFxContent = {
                            if (useGrid) {
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(minSize = 84.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 160.dp, max = 280.dp)
                                ) {
                                    items(TextAnimationType.entries, key = { it.name }) { anim ->
                                        VisualTextAnimationTile(
                                            preset = anim,
                                            isSelected = selectedText.animation == anim,
                                            fillWidth = true,
                                            onClick = {
                                                onUpdateText { it.copy(animation = anim) }
                                                if (anim != TextAnimationType.NONE) {
                                                    onPreviewLayerAnimation(
                                                        selectedText.startTimeMs,
                                                        selectedText.durationMs,
                                                        selectedText.layerAnimation.outDurationMs,
                                                        "IN"
                                                    )
                                                }
                                            }
                                        )
                                    }
                                }
                            } else {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(TextAnimationType.entries) { anim ->
                                        VisualTextAnimationTile(
                                            preset = anim,
                                            isSelected = selectedText.animation == anim,
                                            onClick = {
                                                onUpdateText { it.copy(animation = anim) }
                                                if (anim != TextAnimationType.NONE) {
                                                    onPreviewLayerAnimation(
                                                        selectedText.startTimeMs,
                                                        selectedText.durationMs,
                                                        selectedText.layerAnimation.outDurationMs,
                                                        "IN"
                                                    )
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        },
                        testTagPrefix = "text_anim"
                    )
                }

                TextSubTab.SPACING -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Track", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                        Slider(
                            value = selectedText.letterSpacing.coerceIn(-2f, 12f),
                            onValueChange = { l -> onUpdateText { it.copy(letterSpacing = l) } },
                            valueRange = -2f..12f,
                            modifier = Modifier.weight(1f)
                        )
                        Text("Line", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                        Slider(
                            value = selectedText.lineHeightMultiplier.coerceIn(0.8f, 2.2f),
                            onValueChange = { lh -> onUpdateText { it.copy(lineHeightMultiplier = lh) } },
                            valueRange = 0.8f..2.2f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                TextSubTab.TRANSFORM -> {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Rot", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                            Slider(
                                value = selectedText.rotationDegrees.coerceIn(-180f, 180f),
                                onValueChange = { r -> onUpdateText { it.copy(rotationDegrees = r) } },
                                valueRange = -180f..180f,
                                modifier = Modifier.weight(1f)
                            )
                            Text("Opacity", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                            Slider(
                                value = selectedText.opacity.coerceIn(0.1f, 1f),
                                onValueChange = { op -> onUpdateText { it.copy(opacity = op) } },
                                valueRange = 0.1f..1f,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Dur ${TimeFormatter.formatDuration(selectedText.durationMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false
                            )
                            IconButton(
                                onClick = {
                                    onUpdateText { it.copy(durationMs = (it.durationMs - 500L).coerceAtLeast(300L)) }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("text_duration_decrease_button")
                            ) {
                                Icon(Icons.Filled.Remove, contentDescription = "Decrease text duration")
                            }
                            Slider(
                                value = selectedText.durationMs.coerceIn(300L, 60_000L).toFloat(),
                                onValueChange = { d -> onUpdateText { it.copy(durationMs = d.toLong()) } },
                                valueRange = 300f..60_000f,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    onUpdateText { it.copy(durationMs = (it.durationMs + 500L).coerceAtMost(60_000L)) }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("text_duration_increase_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Increase text duration")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TextSizeControlRow(
    fontSizeSp: Float,
    onChangeSize: (Float) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "Size ${fontSizeSp.toInt()}sp",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            softWrap = false
        )
        IconButton(
            onClick = { onChangeSize(fontSizeSp - 2f) },
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("text_size_decrease_button")
        ) {
            Icon(Icons.Filled.Remove, contentDescription = "Decrease text size")
        }
        Slider(
            value = fontSizeSp.coerceIn(12f, 96f),
            onValueChange = onChangeSize,
            valueRange = 12f..96f,
            modifier = Modifier
                .weight(1f)
                .testTag("text_size_slider")
        )
        IconButton(
            onClick = { onChangeSize(fontSizeSp + 2f) },
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("text_size_increase_button")
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Increase text size")
        }
    }
}
