package com.aistudio.newtube.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aistudio.newtube.data.local.PlaylistEntity
import com.aistudio.newtube.domain.model.AudioStreamOption
import com.aistudio.newtube.domain.model.StreamDetails
import com.aistudio.newtube.domain.model.VideoStreamOption
import com.aistudio.newtube.ui.utils.Formatters

@Composable
fun PlaylistPickerDialog(
    playlists: List<PlaylistEntity>,
    onSelectPlaylist: (Long) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var showCreateField by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save to playlist") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (showCreateField) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Playlist name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("new_playlist_name_input")
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showCreateField = false }) { Text("Cancel") }
                        TextButton(
                            onClick = {
                                if (newName.isNotBlank()) {
                                    onCreatePlaylist(newName.trim())
                                    newName = ""
                                    showCreateField = false
                                }
                            }
                        ) { Text("Create") }
                    }
                } else {
                    TextButton(
                        onClick = { showCreateField = true },
                        modifier = Modifier.testTag("create_playlist_inline_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("New playlist")
                    }
                }

                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(playlists, key = { it.id }) { playlist ->
                        ListItem(
                            headlineContent = { Text(playlist.name) },
                            leadingContent = {
                                Icon(Icons.Outlined.PlaylistPlay, contentDescription = null)
                            },
                            modifier = Modifier
                                .clickable { onSelectPlaylist(playlist.id) }
                                .testTag("pick_playlist_${playlist.id}")
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadOptionsSheet(
    title: String,
    isLoading: Boolean,
    error: String?,
    details: StreamDetails?,
    defaultQualityHeight: Int,
    onStartDownload: (VideoStreamOption?, AudioStreamOption?, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text(
                text = "Download offline",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Saves MP4 to Movies/Suii-Tubee/ or audio to Music/Suii-Tubee/",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(12.dp))

            when {
                isLoading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(26.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("Discovering available streams...")
                    }
                }
                error != null -> {
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                }
                details != null && details.isLive -> {
                    Text(
                        text = "Live streams cannot be downloaded while broadcasting.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                }
                details != null -> {
                    var selectedTab by remember { mutableIntStateOf(0) }
                    val videoOptions = remember(details) { details.allPlayableResolutions }
                    val audioOptions = remember(details) { details.audioStreams }
                    var chosenVideo by remember(details) {
                        mutableStateOf(
                            videoOptions.firstOrNull { it.height <= defaultQualityHeight }
                                ?: videoOptions.firstOrNull()
                        )
                    }
                    var chosenAudio by remember(details) {
                        mutableStateOf(audioOptions.firstOrNull())
                    }

                    TabRow(selectedTabIndex = selectedTab) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = { Text("Video") },
                            icon = { Icon(Icons.Outlined.HighQuality, null) }
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            text = { Text("Audio Only") },
                            icon = { Icon(Icons.Outlined.AudioFile, null) }
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    if (selectedTab == 0) {
                        if (videoOptions.isEmpty()) {
                            Text(
                                text = "No downloadable video streams found.",
                                modifier = Modifier.padding(vertical = 16.dp)
                            )
                        } else {
                            LazyColumn(modifier = Modifier.height(240.dp)) {
                                items(videoOptions, key = { "${it.id}_${it.height}_${it.codecLabel}" }) { opt ->
                                    val sizeLabel = opt.contentLength.takeIf { it > 0 }
                                        ?.let { " • ~${Formatters.formatFileSize(it)}" }.orEmpty()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { chosenVideo = opt }
                                            .padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = chosenVideo == opt,
                                            onClick = { chosenVideo = opt }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${opt.resolution} ${if (opt.fps > 30) "${opt.fps}fps" else ""}".trim(),
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = "${opt.formatName} (${opt.codecLabel})$sizeLabel",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = onDismiss) { Text("Cancel") }
                                TextButton(
                                    enabled = chosenVideo != null,
                                    onClick = {
                                        onStartDownload(chosenVideo, chosenAudio, false)
                                        onDismiss()
                                    },
                                    modifier = Modifier.testTag("confirm_download_video")
                                ) {
                                    Text("Download Video")
                                }
                            }
                        }
                    } else {
                        if (audioOptions.isEmpty()) {
                            Text(
                                text = "No audio-only streams found.",
                                modifier = Modifier.padding(vertical = 16.dp)
                            )
                        } else {
                            LazyColumn(modifier = Modifier.height(220.dp)) {
                                items(audioOptions, key = { "${it.id}_${it.bitrate}" }) { audio ->
                                    val sizeLabel = audio.contentLength.takeIf { it > 0 }
                                        ?.let { " • ~${Formatters.formatFileSize(it)}" }.orEmpty()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { chosenAudio = audio }
                                            .padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = chosenAudio == audio,
                                            onClick = { chosenAudio = audio }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${audio.formatName} • ${audio.bitrate} kbps",
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = "${audio.codecLabel}$sizeLabel",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = onDismiss) { Text("Cancel") }
                                TextButton(
                                    enabled = chosenAudio != null,
                                    onClick = {
                                        onStartDownload(null, chosenAudio, true)
                                        onDismiss()
                                    },
                                    modifier = Modifier.testTag("confirm_download_audio")
                                ) {
                                    Text("Download Audio")
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
