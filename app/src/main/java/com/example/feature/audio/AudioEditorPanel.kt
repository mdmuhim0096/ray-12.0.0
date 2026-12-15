package com.example.feature.audio

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.designsystem.CoralStudio
import com.example.core.designsystem.MonoTimeStyle
import com.example.core.util.TimeFormatter
import com.example.domain.model.AudioClipItem
import com.example.domain.model.VideoClipItem
import com.example.domain.model.VoiceEffectType
import com.example.engine.audio.SoundEffectPreset
import java.util.Locale

private enum class AudioSubTab(val label: String) {
    MIX("Volume & Fade"),
    SFX("Sound FX"),
    VOICE("Voice FX")
}

@Composable
fun AudioEditorPanel(
    audioClips: List<AudioClipItem>,
    selectedAudio: AudioClipItem?,
    selectedVideo: VideoClipItem?,
    isRecordingVoiceover: Boolean,
    voiceoverElapsedMs: Long,
    onSelectAudio: (String) -> Unit,
    onImportAudio: (Uri) -> Unit,
    onExtractVideoAudio: () -> Unit,
    onStartVoiceover: () -> Unit,
    onStopVoiceover: () -> Unit,
    onPermissionDenied: (String) -> Unit,
    onAddSoundEffect: (SoundEffectPreset) -> Unit,
    onUpdateAudio: ((AudioClipItem) -> AudioClipItem) -> Unit,
    onSetAudioDuration: (Long) -> Unit,
    onSplitAudio: () -> Unit,
    onDeleteAudio: () -> Unit,
    onDeleteAudioById: (String) -> Unit
) {
    val context = LocalContext.current
    var subTab by remember { mutableStateOf(AudioSubTab.MIX) }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        uris.forEach(onImportAudio)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onStartVoiceover()
        } else {
            onPermissionDenied("Microphone permission is needed to record voiceovers.")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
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
                        onClick = { audioPicker.launch(arrayOf("audio/*")) },
                        modifier = Modifier.testTag("audio_import_music_button")
                    ) {
                        Icon(Icons.Filled.LibraryMusic, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Music", maxLines = 1, softWrap = false)
                    }
                }
                if (selectedVideo != null) {
                    item {
                        FilledTonalButton(
                            onClick = onExtractVideoAudio,
                            modifier = Modifier.testTag("audio_extract_button")
                        ) {
                            Icon(Icons.Filled.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Extract", maxLines = 1, softWrap = false)
                        }
                    }
                }
                item {
                    FilledTonalButton(
                        onClick = {
                            if (isRecordingVoiceover) {
                                onStopVoiceover()
                            } else {
                                val hasMic = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasMic) {
                                    onStartVoiceover()
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        colors = if (isRecordingVoiceover) {
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = CoralStudio,
                                contentColor = MaterialTheme.colorScheme.onError
                            )
                        } else {
                            ButtonDefaults.filledTonalButtonColors()
                        },
                        modifier = Modifier.testTag("audio_voiceover_button")
                    ) {
                        Icon(
                            imageVector = if (isRecordingVoiceover) Icons.Filled.Stop else Icons.Filled.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        if (isRecordingVoiceover) {
                            Text(
                                text = "Stop ${TimeFormatter.formatDuration(voiceoverElapsedMs)}",
                                style = MonoTimeStyle,
                                maxLines = 1,
                                softWrap = false
                            )
                        } else {
                            Text("Record", maxLines = 1, softWrap = false)
                        }
                    }
                }

                items(AudioSubTab.entries) { tab ->
                    FilterChip(
                        selected = subTab == tab,
                        onClick = { subTab = tab },
                        label = { Text(tab.label, maxLines = 1, softWrap = false) }
                    )
                }
            }

            if (selectedAudio != null) {
                IconButton(
                    onClick = onSplitAudio,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("audio_split_button")
                ) {
                    Icon(
                        Icons.Filled.ContentCut,
                        contentDescription = "Split audio at playhead",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onDeleteAudio,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("delete_audio_button")
                ) {
                    Icon(
                        Icons.Filled.DeleteOutline,
                        contentDescription = "Delete selected audio",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        if (audioClips.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(audioClips, key = { it.id }) { clip ->
                    val prefix = when {
                        clip.isSoundEffect -> "SFX: "
                        clip.isVoiceover -> "Mic: "
                        else -> ""
                    }
                    FilterChip(
                        selected = clip.id == selectedAudio?.id,
                        onClick = { onSelectAudio(clip.id) },
                        label = {
                            Text(
                                text = "$prefix${clip.displayName}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { onDeleteAudioById(clip.id) },
                                modifier = Modifier
                                    .size(22.dp)
                                    .testTag("delete_audio_chip_${clip.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Remove ${clip.displayName}",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    )
                }
            }
        }

        when (subTab) {
            AudioSubTab.SFX -> {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(SoundEffectPreset.entries) { preset ->
                        FilledTonalButton(onClick = { onAddSoundEffect(preset) }) {
                            Text("+ ${preset.label}", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }

            AudioSubTab.VOICE -> {
                if (selectedAudio == null) {
                    Text(
                        text = "Add or select an audio track to apply voice effects.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(VoiceEffectType.entries) { fx ->
                            FilterChip(
                                selected = selectedAudio.voiceEffect == fx,
                                onClick = { onUpdateAudio { it.copy(voiceEffect = fx) } },
                                label = { Text(fx.label, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }
            }

            AudioSubTab.MIX -> {
                if (selectedAudio == null) {
                    Text(
                        text = "Import music, extract video audio, or record a voiceover.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = { onUpdateAudio { it.copy(isMuted = !it.isMuted) } },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (selectedAudio.isMuted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                                    contentDescription = "Toggle mute",
                                    tint = if (selectedAudio.isMuted) CoralStudio else MaterialTheme.colorScheme.primary
                                )
                            }
                            Text("Vol", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                            Slider(
                                value = selectedAudio.volume.coerceIn(0f, 1.5f),
                                onValueChange = { v -> onUpdateAudio { it.copy(volume = v) } },
                                valueRange = 0f..1.5f,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = String.format(Locale.US, "In %.1fs", selectedAudio.fadeInMs / 1000f),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false
                            )
                            Slider(
                                value = selectedAudio.fadeInMs.coerceIn(0L, 3000L).toFloat(),
                                onValueChange = { f -> onUpdateAudio { it.copy(fadeInMs = f.toLong()) } },
                                valueRange = 0f..3000f,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = String.format(Locale.US, "Out %.1fs", selectedAudio.fadeOutMs / 1000f),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false
                            )
                            Slider(
                                value = selectedAudio.fadeOutMs.coerceIn(0L, 3000L).toFloat(),
                                onValueChange = { f -> onUpdateAudio { it.copy(fadeOutMs = f.toLong()) } },
                                valueRange = 0f..3000f,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        if (selectedAudio != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Dur ${TimeFormatter.formatDuration(selectedAudio.effectiveDurationMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false
                )
                IconButton(
                    onClick = {
                        onSetAudioDuration((selectedAudio.effectiveDurationMs - 500L).coerceAtLeast(300L))
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("audio_duration_decrease_button")
                ) {
                    Icon(Icons.Filled.Remove, contentDescription = "Decrease audio duration")
                }
                Slider(
                    value = selectedAudio.effectiveDurationMs.coerceIn(300L, 60_000L).toFloat(),
                    onValueChange = { d -> onSetAudioDuration(d.toLong()) },
                    valueRange = 300f..60_000f,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        onSetAudioDuration((selectedAudio.effectiveDurationMs + 500L).coerceAtMost(120_000L))
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("audio_duration_increase_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Increase audio duration")
                }
            }
        }
    }
}
