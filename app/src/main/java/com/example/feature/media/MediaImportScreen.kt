package com.example.feature.media

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.R
import kotlinx.coroutines.launch
import com.example.core.designsystem.MonoTimeStyle
import com.example.core.model.MediaType
import com.example.core.util.TimeFormatter
import com.example.domain.model.MediaAsset
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaImportScreen(
    viewModel: MediaImportViewModel,
    onNavigateBack: () -> Unit,
    onOpenEditor: (projectId: String) -> Unit,
    onOpenDownloader: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var sortExpanded by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val visualMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        viewModel.importUris(uris, MediaType.VIDEO)
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        viewModel.importUris(uris, MediaType.VIDEO)
    }

    val audioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        viewModel.importUris(uris, MediaType.AUDIO)
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is MediaImportEvent.OpenEditor -> onOpenEditor(event.projectId)
                is MediaImportEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    uiState.previewAsset?.let { asset ->
        val isPreviewStaged = uiState.stagedAssets.any {
            it.id == asset.id || (it.uriString == asset.uriString && it.displayName == asset.displayName)
        }
        MediaPreviewDialog(
            asset = asset,
            isStaged = isPreviewStaged,
            onToggleStage = {
                viewModel.toggleStageFromPreview(asset)
                viewModel.dismissPreview()
            },
            onDismiss = viewModel::dismissPreview
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.action_import_media),
                        style = MaterialTheme.typography.headlineSmall
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("media_import_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { sortExpanded = true }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = "Sort media"
                            )
                        }
                        DropdownMenu(
                            expanded = sortExpanded,
                            onDismissRequest = { sortExpanded = false }
                        ) {
                            MediaSortOption.entries.forEach { opt ->
                                DropdownMenuItem(
                                    text = { Text(opt.label) },
                                    onClick = {
                                        sortExpanded = false
                                        viewModel.selectSort(opt)
                                    }
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            if (uiState.stagedAssets.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${uiState.stagedAssets.size} clip(s) selected",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Ready to add to timeline",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = viewModel::confirmImportAndOpenEditor,
                            enabled = !uiState.isProcessing,
                            modifier = Modifier.testTag("confirm_import_button")
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add to Studio", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (uiState.isProcessing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // Pickers Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        runCatching {
                            visualMediaLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        }.onFailure {
                            runCatching {
                                documentPickerLauncher.launch(arrayOf("video/*", "image/*"))
                            }.onFailure {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Unable to open gallery picker on this device")
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("pick_visual_media_button")
                ) {
                    Icon(Icons.Filled.VideoFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Gallery", maxLines = 1, softWrap = false)
                }

                FilledTonalButton(
                    onClick = {
                        runCatching {
                            audioLauncher.launch(arrayOf("audio/*"))
                        }.onFailure {
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Unable to open audio picker on this device")
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("pick_audio_button")
                ) {
                    Icon(Icons.Filled.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Audio", maxLines = 1, softWrap = false)
                }

                OutlinedButton(
                    onClick = {
                        runCatching {
                            documentPickerLauncher.launch(arrayOf("video/*", "image/*", "audio/*"))
                        }.onFailure {
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Unable to open file browser on this device")
                            }
                        }
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("pick_files_button")
                ) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = "Browse files", modifier = Modifier.size(18.dp))
                }

                OutlinedButton(
                    onClick = onOpenDownloader,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("open_url_downloader_button")
                ) {
                    Icon(Icons.Filled.CloudDownload, contentDescription = "Download from URL", modifier = Modifier.size(18.dp))
                }
            }

            // Search & Filter
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = viewModel::updateSearchQuery,
                placeholder = { Text("Search imported files...") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear")
                        }
                    }
                },
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(MediaFilterTab.entries) { tab ->
                    FilterChip(
                        selected = uiState.selectedFilter == tab,
                        onClick = { viewModel.selectFilter(tab) },
                        label = { Text(tab.label, maxLines = 1, softWrap = false) }
                    )
                }
            }

            if (uiState.stagedAssets.isEmpty() && uiState.libraryAssets.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Image,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "Import videos, photos, or audio",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Supports MP4, MOV, JPEG, PNG, MP3, WAV, and AAC. Tap any imported clip to preview before editing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(148.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (uiState.stagedAssets.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = "Selected for Import (${uiState.stagedAssets.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        items(uiState.stagedAssets, key = { "staged_${it.id}" }) { asset ->
                            MediaAssetGridCard(
                                asset = asset,
                                isStaged = true,
                                onPreview = { viewModel.openPreview(asset) },
                                onAction = { viewModel.removeStagedAsset(asset.id) }
                            )
                        }
                    }

                    if (uiState.libraryAssets.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = "Recent Media Library (${uiState.libraryAssets.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        items(uiState.libraryAssets, key = { "lib_${it.id}" }) { asset ->
                            MediaAssetGridCard(
                                asset = asset,
                                isStaged = false,
                                onPreview = { viewModel.openPreview(asset) },
                                onAction = { viewModel.stageFromLibrary(asset) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaAssetGridCard(
    asset: MediaAsset,
    isStaged: Boolean,
    onPreview: () -> Unit,
    onAction: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onPreview),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(
            width = if (isStaged) 1.5.dp else 1.dp,
            color = if (isStaged) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                val thumbFile = asset.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
                if (thumbFile != null) {
                    AsyncImage(
                        model = thumbFile,
                        contentDescription = asset.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (asset.mediaType == MediaType.IMAGE) {
                    AsyncImage(
                        model = asset.uriString,
                        contentDescription = asset.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (asset.mediaType == MediaType.AUDIO) {
                                Icons.Filled.AudioFile
                            } else {
                                Icons.Filled.VideoFile
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                // Action chip (remove or add) with >= 48dp touch target
                IconButton(
                    onClick = onAction,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .minimumInteractiveComponentSize()
                        .testTag("media_card_action_${asset.id}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(0xCC0B0D14)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isStaged) Icons.Filled.Close else Icons.Filled.Add,
                            contentDescription = if (isStaged) "Remove from selection" else "Add to selection",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // Type & duration badge
                Surface(
                    color = Color(0xCC0B0D14),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (asset.mediaType == MediaType.VIDEO) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                        Text(
                            text = if (asset.durationMillis > 0 && asset.mediaType != MediaType.IMAGE) {
                                TimeFormatter.formatDuration(asset.durationMillis)
                            } else {
                                asset.mediaType.name
                            },
                            style = MonoTimeStyle,
                            color = Color.White
                        )
                    }
                }
            }

            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text(
                    text = asset.displayName,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (asset.width > 0 && asset.height > 0) {
                    Text(
                        text = "${asset.width}×${asset.height}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaPreviewDialog(
    asset: MediaAsset,
    isStaged: Boolean,
    onToggleStage: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = {
            Text(
                text = asset.displayName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (asset.mediaType == MediaType.IMAGE) {
                    AsyncImage(
                        model = asset.thumbnailPath?.let { File(it) } ?: asset.uriString,
                        contentDescription = asset.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(Color.Black)
                    )
                } else {
                    var previewError by remember(asset.uriString) { mutableStateOf(false) }
                    val exoPlayer = remember(asset.uriString) {
                        runCatching {
                            ExoPlayer.Builder(context.applicationContext).build().apply {
                                addListener(object : Player.Listener {
                                    override fun onPlayerError(error: PlaybackException) {
                                        previewError = true
                                    }
                                })
                                setMediaItem(MediaItem.fromUri(Uri.parse(asset.uriString)))
                                prepare()
                                playWhenReady = true
                            }
                        }.onFailure {
                            previewError = true
                        }.getOrNull()
                    }
                    DisposableEffect(exoPlayer) {
                        onDispose {
                            runCatching { exoPlayer?.release() }
                        }
                    }
                    if (previewError || exoPlayer == null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .background(Color.Black),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Preview unavailable — clip can still be added to timeline",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    } else {
                        AndroidView(
                            factory = { ctx ->
                                runCatching {
                                    PlayerView(ctx).apply {
                                        player = exoPlayer
                                        useController = true
                                    }
                                }.getOrElse {
                                    android.widget.FrameLayout(ctx)
                                }
                            },
                            update = { view ->
                                val pv = view as? PlayerView ?: return@AndroidView
                                runCatching {
                                    if (pv.player !== exoPlayer) {
                                        pv.player = exoPlayer
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .background(Color.Black)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Type: ${asset.mediaType.name}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (asset.durationMillis > 0) {
                        Text(
                            text = "Duration: ${TimeFormatter.formatDuration(asset.durationMillis)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (isStaged) {
                OutlinedButton(
                    onClick = onToggleStage,
                    modifier = Modifier.testTag("preview_dialog_toggle_button")
                ) {
                    Text("Remove", maxLines = 1, softWrap = false)
                }
            } else {
                Button(
                    onClick = onToggleStage,
                    modifier = Modifier.testTag("preview_dialog_toggle_button")
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Select Clip", maxLines = 1, softWrap = false)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", maxLines = 1, softWrap = false)
            }
        }
    )
}
