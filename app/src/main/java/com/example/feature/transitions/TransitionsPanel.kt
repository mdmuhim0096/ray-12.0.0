package com.example.feature.transitions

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilledTonalButton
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
import com.example.domain.model.TransitionCategory
import com.example.domain.model.TransitionPreset
import com.example.domain.model.VideoClipItem
import com.example.feature.editor.VisualTransitionTile
import java.util.Locale

@Composable
fun TransitionsPanel(
    selectedClip: VideoClipItem?,
    onSetTransition: (TransitionPreset, Long) -> Unit,
    onPreviewTransition: () -> Unit,
    useGrid: Boolean = true
) {
    if (selectedClip == null) {
        Text(
            text = "Select a clip to apply an outgoing transition.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
        return
    }

    var selectedCategory by remember { mutableStateOf(TransitionCategory.ALL) }
    var searchQuery by remember { mutableStateOf("") }

    val filteredTransitions = remember(selectedCategory, searchQuery) {
        val q = searchQuery.trim()
        TransitionPreset.entries.filter { preset ->
            val matchesCat = when (selectedCategory) {
                TransitionCategory.ALL -> true
                TransitionCategory.VIRAL -> preset == TransitionPreset.NONE || preset.isViral
                else -> preset == TransitionPreset.NONE || preset.category == selectedCategory
            }
            val matchesQuery = q.isEmpty() || preset.label.contains(q, ignoreCase = true)
            matchesCat && matchesQuery
        }
    }

    val tr = selectedClip.transitionOut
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
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        "Search transitions (${TransitionPreset.entries.size - 1})",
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
                            Icon(Icons.Filled.Clear, contentDescription = "Clear search", modifier = Modifier.size(14.dp))
                        }
                    }
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("transitions_search_field")
            )
            if (tr.preset != TransitionPreset.NONE) {
                IconButton(
                    onClick = { onSetTransition(TransitionPreset.NONE, 600L) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("delete_transition_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Remove transition",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(TransitionCategory.entries) { category ->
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
                    modifier = Modifier.testTag("transition_cat_${category.name}")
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
                    .heightIn(min = 180.dp, max = 320.dp)
            ) {
                items(filteredTransitions, key = { it.name }) { preset ->
                    VisualTransitionTile(
                        preset = preset,
                        isSelected = tr.preset == preset,
                        fillWidth = true,
                        onClick = {
                            onSetTransition(preset, tr.durationMs)
                        }
                    )
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredTransitions, key = { it.name }) { preset ->
                    VisualTransitionTile(
                        preset = preset,
                        isSelected = tr.preset == preset,
                        onClick = {
                            onSetTransition(preset, tr.durationMs)
                        }
                    )
                }
            }
        }

        if (tr.preset != TransitionPreset.NONE) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = String.format(Locale.US, "%.1fs", tr.durationMs / 1000f),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false
                )
                Slider(
                    value = tr.durationMs.coerceIn(200L, 2000L).toFloat(),
                    onValueChange = { onSetTransition(tr.preset, it.toLong()) },
                    valueRange = 200f..2000f,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = onPreviewTransition,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("preview_transition_button")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Preview", maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
