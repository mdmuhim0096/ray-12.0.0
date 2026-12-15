package com.example.feature.export

import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.core.designsystem.CyanElectric
import com.example.core.designsystem.MonoTimeStyle
import com.example.core.model.FrameRatePreset
import com.example.core.model.ResolutionPreset
import com.example.core.util.TimeFormatter
import com.example.domain.model.ExportQualityPreset
import com.example.domain.model.VideoCodecPreset
import com.example.engine.rendering.ExportRenderState
import java.io.File
import java.util.Locale

@kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExportScreen(
    viewModel: ExportViewModel,
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val renderState = uiState.renderState
    val isExporting = renderState is ExportRenderState.Exporting

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Export Video", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (isExporting) viewModel.cancelExport()
                            onNavigateBack()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("export_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Project Summary Card
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Movie,
                        contentDescription = null,
                        tint = CyanElectric,
                        modifier = Modifier.size(32.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = uiState.project?.name ?: "Ray Project",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${uiState.timeline.videoClips.size} clip(s) • ${
                                TimeFormatter.formatDuration(uiState.timeline.totalDurationMillis())
                            } • ${uiState.timeline.canvas.aspectRatio.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = String.format(Locale.US, "~%.1f MB", uiState.estimatedSizeMb),
                        style = MonoTimeStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            when (renderState) {
                is ExportRenderState.Completed -> {
                    ExportCompletedCard(
                        state = renderState,
                        onShare = {
                            val shareUri = renderState.galleryUri?.let { Uri.parse(it) } ?: runCatching {
                                FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    File(renderState.outputPath)
                                )
                            }.getOrNull()

                            if (shareUri != null) {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "video/mp4"
                                    putExtra(Intent.EXTRA_STREAM, shareUri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share exported video"))
                            }
                        },
                        onExportAnother = viewModel::resetState
                    )
                }

                is ExportRenderState.Exporting -> {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(renderState.stage, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${renderState.progressPercent}%",
                                    style = MonoTimeStyle,
                                    color = CyanElectric
                                )
                            }
                            LinearProgressIndicator(
                                progress = { (renderState.progressPercent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                            )
                            OutlinedButton(
                                onClick = viewModel::cancelExport,
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Cancel Export", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }

                else -> {
                    if (renderState is ExportRenderState.Failed) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = renderState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    // Resolution
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Resolution", style = MaterialTheme.typography.titleSmall)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ResolutionPreset.entries.forEach { res ->
                                FilterChip(
                                    selected = uiState.config.resolution == res,
                                    onClick = { viewModel.selectResolution(res) },
                                    label = { Text(res.label, maxLines = 1, softWrap = false) }
                                )
                            }
                        }
                    }

                    // Frame Rate
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Frame Rate", style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FrameRatePreset.entries.forEach { fps ->
                                FilterChip(
                                    selected = uiState.config.frameRate == fps,
                                    onClick = { viewModel.selectFrameRate(fps) },
                                    label = { Text(fps.label, maxLines = 1, softWrap = false) }
                                )
                            }
                        }
                    }

                    // Quality & Bitrate
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val mbps = uiState.config.targetBitrateBps() / 1_000_000f
                        Text(
                            text = String.format(Locale.US, "Quality (%.1f Mbps)", mbps),
                            style = MaterialTheme.typography.titleSmall
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExportQualityPreset.entries.forEach { q ->
                                FilterChip(
                                    selected = uiState.config.quality == q,
                                    onClick = { viewModel.selectQuality(q) },
                                    label = { Text(q.label, maxLines = 1, softWrap = false) }
                                )
                            }
                        }
                    }

                    // Codec
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Video Codec", style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VideoCodecPreset.entries.forEach { codec ->
                                val enabled = codec == VideoCodecPreset.H264 || uiState.isHevcSupported
                                FilterChip(
                                    selected = uiState.config.codec == codec,
                                    enabled = enabled,
                                    onClick = { viewModel.selectCodec(codec) },
                                    label = {
                                        Text(
                                            text = if (enabled) codec.label else "${codec.label} (Unsupported)",
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                )
                            }
                        }
                    }

                    // Save to gallery toggle
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Save to Gallery", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Saves rendered MP4 to Movies/Ray",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = uiState.config.saveToGallery,
                                onCheckedChange = viewModel::toggleSaveToGallery
                            )
                        }
                    }

                    Button(
                        onClick = viewModel::startExport,
                        enabled = !uiState.isLoading && uiState.timeline.videoClips.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("start_export_button")
                    ) {
                        Icon(Icons.Filled.Upload, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Render & Export MP4", style = MaterialTheme.typography.titleSmall, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun ExportCompletedCard(
    state: ExportRenderState.Completed,
    onShare: () -> Unit,
    onExportAnother: () -> Unit
) {
    val context = LocalContext.current
    val player = remember(state.outputPath) {
        ExoPlayer.Builder(context.applicationContext).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(File(state.outputPath))))
            prepare()
        }
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = CyanElectric,
                    modifier = Modifier.size(26.dp)
                )
                Column {
                    Text("Export Complete", style = MaterialTheme.typography.titleMedium)
                    val mb = state.fileSizeBytes / (1024f * 1024f)
                    Text(
                        text = String.format(
                            Locale.US,
                            "%.1f MB • %s",
                            mb,
                            if (state.galleryUri != null) "Saved to Movies/Ray" else "Saved locally"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            ) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            this.player = player
                            useController = true
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onExportAnother,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("New Settings", maxLines = 1, softWrap = false)
                }
                Button(
                    onClick = onShare,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share Video", maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
