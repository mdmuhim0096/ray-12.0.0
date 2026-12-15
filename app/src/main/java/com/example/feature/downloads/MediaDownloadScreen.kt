package com.example.feature.downloads

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.engine.media.DownloadOutputFormat
import com.example.engine.media.DownloadProgressState
import com.example.engine.media.DownloadedMediaItem
import com.example.engine.media.MediaUrlResolver

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaDownloadScreen(
    viewModel: MediaDownloadViewModel,
    onNavigateBack: () -> Unit,
    onOpenEditor: (projectId: String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboardManager = LocalClipboardManager.current

    var pendingSafItem by remember { mutableStateOf<DownloadedMediaItem?>(null) }

    val localVideoExtractLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.extractAudioFromLocalVideo(uri)
        }
    }

    val saveAsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { destUri ->
        val item = pendingSafItem
        pendingSafItem = null
        if (destUri != null && item != null) {
            viewModel.saveItemToCustomUri(item.id, destUri)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is MediaDownloadEvent.OpenEditor -> onOpenEditor(event.projectId)
                is MediaDownloadEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    uiState.previewItem?.let { item ->
        DownloadedMediaPreviewDialog(
            item = item,
            onEditInStudio = { viewModel.editInStudio(item) },
            onDismiss = viewModel::dismissPreview
        )
    }

    val isDownloadingOrBusy = when (uiState.progressState) {
        is DownloadProgressState.Resolving,
        is DownloadProgressState.Downloading,
        is DownloadProgressState.ExtractingAudio,
        is DownloadProgressState.Importing -> true
        else -> uiState.isPreparingProject
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.download_screen_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = stringResource(R.string.download_screen_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("download_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CloudDownload,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Direct Media URL & Audio Extractor",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            OutlinedTextField(
                                value = uiState.urlInput,
                                onValueChange = viewModel::updateUrlInput,
                                label = { Text("Media URL (MP4, MOV, M4A, MP3, or web video)") },
                                placeholder = { Text("https://example.com/clip.mp4") },
                                singleLine = true,
                                leadingIcon = {
                                    Icon(Icons.Filled.Link, contentDescription = null)
                                },
                                trailingIcon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (uiState.urlInput.isNotEmpty()) {
                                            IconButton(onClick = { viewModel.updateUrlInput("") }) {
                                                Icon(Icons.Filled.Close, contentDescription = "Clear URL")
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                val clip = clipboardManager.getText()?.text
                                                if (!clip.isNullOrBlank()) {
                                                    viewModel.updateUrlInput(clip)
                                                }
                                            },
                                            modifier = Modifier.testTag("paste_url_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.ContentPaste,
                                                contentDescription = "Paste link from clipboard"
                                            )
                                        }
                                    }
                                },
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("download_url_input")
                            )

                            OutlinedTextField(
                                value = uiState.customTitleInput,
                                onValueChange = viewModel::updateCustomTitle,
                                label = { Text("Custom file name (optional)") },
                                placeholder = { Text("My_Clip_Name") },
                                singleLine = true,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("download_title_input")
                            )

                            Text(
                                text = "Output Format",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                DownloadOutputFormat.entries.forEach { format ->
                                    FormatOptionCard(
                                        format = format,
                                        selected = uiState.outputFormat == format,
                                        onClick = { viewModel.selectOutputFormat(format) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Save to File Manager",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "Copies to Downloads/Ray Media for personal use",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = uiState.saveToFileManager,
                                    onCheckedChange = viewModel::setSaveToFileManager,
                                    modifier = Modifier.testTag("save_to_files_switch")
                                )
                            }

                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val stacked = maxWidth < 320.dp
                                if (stacked) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = viewModel::startDownload,
                                            enabled = !isDownloadingOrBusy,
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .minimumInteractiveComponentSize()
                                                .testTag("start_download_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Download,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (uiState.outputFormat == DownloadOutputFormat.AUDIO_ONLY) {
                                                    "Download Audio"
                                                } else {
                                                    "Download Video"
                                                },
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { localVideoExtractLauncher.launch(arrayOf("video/*")) },
                                            enabled = !isDownloadingOrBusy,
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .minimumInteractiveComponentSize()
                                                .testTag("extract_local_audio_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.MusicNote,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Video -> M4A", maxLines = 1, softWrap = false)
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Button(
                                            onClick = viewModel::startDownload,
                                            enabled = !isDownloadingOrBusy,
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .minimumInteractiveComponentSize()
                                                .testTag("start_download_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Download,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (uiState.outputFormat == DownloadOutputFormat.AUDIO_ONLY) {
                                                    "Download Audio"
                                                } else {
                                                    "Download Video"
                                                },
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }

                                        OutlinedButton(
                                            onClick = { localVideoExtractLauncher.launch(arrayOf("video/*")) },
                                            enabled = !isDownloadingOrBusy,
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("extract_local_audio_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.MusicNote,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Video -> M4A", maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    DownloadStatusBanner(
                        state = uiState.progressState,
                        onCancel = viewModel::cancelActiveTask,
                        onDismiss = viewModel::dismissStatusBanner
                    )
                }

                item {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Policy,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Supports direct MP4, MOV, WEBM, MP3, M4A, WAV links, public web <video>/<audio> pages, and Android Share-Sheet links. YouTube, Instagram, Facebook, TikTok, and X links are disabled per Google Play policy.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Downloaded & Extracted (${uiState.items.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(DownloadedFilterTab.entries) { tab ->
                                FilterChip(
                                    selected = uiState.filterTab == tab,
                                    onClick = { viewModel.selectFilterTab(tab) },
                                    label = { Text(tab.label, maxLines = 1, softWrap = false) },
                                    modifier = Modifier.testTag("download_filter_${tab.name}")
                                )
                            }
                        }
                    }
                }

                if (uiState.items.isEmpty()) {
                    item {
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = "No downloaded media yet",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Paste a direct video or audio link above, share a link to Ray from your browser, or convert any local video into an M4A audio track.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(uiState.items, key = { it.id }) { item ->
                        DownloadedMediaItemCard(
                            item = item,
                            isActionDisabled = isDownloadingOrBusy,
                            onPreview = { viewModel.openPreview(item) },
                            onEditInStudio = { viewModel.editInStudio(item) },
                            onExtractAudio = { viewModel.extractAudioFromItem(item) },
                            onSaveToFileManager = { viewModel.saveToFileManager(item) },
                            onSaveAsSaf = {
                                pendingSafItem = item
                                val ext = java.io.File(item.localFilePath).extension.ifBlank {
                                    if (item.mediaType == com.example.core.model.MediaType.AUDIO) "m4a" else "mp4"
                                }
                                val suggestedName = "${MediaUrlResolver.sanitizeFilename(item.title)}.$ext"
                                saveAsLauncher.launch(suggestedName)
                            },
                            onDelete = { viewModel.deleteItem(item.id) }
                        )
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}
