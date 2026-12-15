package com.example.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.model.ProjectSortOrder

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenEditor: (projectId: String) -> Unit,
    onOpenMediaImport: () -> Unit,
    onOpenDownloader: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is HomeEvent.OpenEditor -> onOpenEditor(event.projectId)
                is HomeEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    when (val dialog = uiState.dialogState) {
        HomeDialogState.Hidden -> Unit
        is HomeDialogState.CreateProject -> {
            CreateProjectDialog(
                initialAspectRatio = dialog.initialAspectRatio,
                onDismiss = viewModel::dismissDialog,
                onCreate = viewModel::createProject
            )
        }
        is HomeDialogState.RenameProject -> {
            RenameProjectDialog(
                project = dialog.project,
                onDismiss = viewModel::dismissDialog,
                onConfirm = { newName -> viewModel.renameProject(dialog.project.id, newName) }
            )
        }
        is HomeDialogState.DeleteProject -> {
            DeleteProjectConfirmDialog(
                project = dialog.project,
                onDismiss = viewModel::dismissDialog,
                onConfirm = { viewModel.deleteProject(dialog.project.id) }
            )
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val columns = when {
                maxWidth >= 900.dp -> 3
                maxWidth >= 600.dp -> 2
                else -> 1
            }

            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 1100.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item(span = { GridItemSpan(columns) }) {
                        StudioTopHeader(
                            themeMode = uiState.preferences.themeMode,
                            onToggleTheme = viewModel::onToggleThemeQuick,
                            onOpenSettings = onOpenSettings
                        )
                    }

                    item(span = { GridItemSpan(columns) }) {
                        StudioHeroCard(
                            onNewProject = { viewModel.showCreateDialog() },
                            onImportMedia = onOpenMediaImport
                        )
                    }

                    item(span = { GridItemSpan(columns) }) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable(onClick = onOpenDownloader)
                                .testTag("open_downloader_button"),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CloudDownload,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "Media Downloader & M4A Extractor",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Download video or audio-only, save to File Manager & edit",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                FilledTonalButton(
                                    onClick = onOpenDownloader,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text("Open", maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }

                    item(span = { GridItemSpan(columns) }) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Quick Start Ratios",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            AspectRatioQuickStrip(
                                onRatioSelected = { preset -> viewModel.showCreateDialog(preset) }
                            )
                        }
                    }

                    item(span = { GridItemSpan(columns) }) {
                        ProjectsHeaderAndSearch(
                            projectCount = uiState.projects.size,
                            searchQuery = uiState.searchQuery,
                            sortOrder = uiState.sortOrder,
                            onSearchQueryChanged = viewModel::onSearchQueryChanged,
                            onSortOrderSelected = viewModel::onSortOrderSelected
                        )
                    }

                    if (!uiState.isLoading && uiState.projects.isEmpty()) {
                        item(span = { GridItemSpan(columns) }) {
                            HomeEmptyState(
                                isFiltered = uiState.searchQuery.isNotBlank(),
                                onCreateProject = { viewModel.showCreateDialog() },
                                onClearFilter = { viewModel.onSearchQueryChanged("") }
                            )
                        }
                    } else {
                        items(
                            items = uiState.projects,
                            key = { it.id }
                        ) { project ->
                            ProjectGridCard(
                                project = project,
                                onOpen = { onOpenEditor(project.id) },
                                onRename = { viewModel.showRenameDialog(project) },
                                onDuplicate = { viewModel.duplicateProject(project.id) },
                                onDelete = { viewModel.showDeleteDialog(project) }
                            )
                        }
                    }

                    item(span = { GridItemSpan(columns) }) {
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectsHeaderAndSearch(
    projectCount: Int,
    searchQuery: String,
    sortOrder: ProjectSortOrder,
    onSearchQueryChanged: (String) -> Unit,
    onSortOrderSelected: (ProjectSortOrder) -> Unit
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.recent_projects_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1
                )
                Text(
                    text = "($projectCount)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Box {
                FilterChip(
                    selected = false,
                    onClick = { sortMenuExpanded = true },
                    label = { Text(sortOrder.label, maxLines = 1, softWrap = false) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Sort,
                            contentDescription = "Sort projects"
                        )
                    },
                    modifier = Modifier.testTag("project_sort_button")
                )

                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false }
                ) {
                    ProjectSortOrder.entries.forEach { order ->
                        DropdownMenuItem(
                            text = { Text(order.label) },
                            onClick = {
                                sortMenuExpanded = false
                                onSortOrderSelected(order)
                            }
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChanged,
            placeholder = { Text("Search projects...") },
            singleLine = true,
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = stringResource(R.string.cd_search_projects)
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChanged("") }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_clear_search)
                        )
                    }
                }
            },
            shape = MaterialTheme.shapes.medium,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("project_search_input")
        )
    }
}
