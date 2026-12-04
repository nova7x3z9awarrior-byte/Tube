package com.aistudio.newtube.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.aistudio.newtube.domain.model.PlaylistSummary
import com.aistudio.newtube.domain.model.SearchResultItem
import com.aistudio.newtube.domain.model.VideoItem
import com.aistudio.newtube.ui.components.VideoCard
import com.aistudio.newtube.ui.utils.Formatters
import com.aistudio.newtube.ui.viewmodels.ChannelViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelScreen(
    viewModel: ChannelViewModel,
    initialChannelName: String,
    isSubscribed: Boolean,
    onToggleSubscribe: (channelId: String, name: String, url: String, avatar: String, subCount: Long) -> Unit,
    onPlayVideo: (VideoItem, List<VideoItem>) -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
    onWatchLater: (VideoItem) -> Unit,
    onAddToPlaylist: (VideoItem) -> Unit,
    onDownload: (VideoItem) -> Unit,
    onBack: () -> Unit,
    bottomPadding: Dp = 0.dp
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val channel = state.channel

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            ),
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.testTag("channel_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            title = {
                Text(
                    text = channel?.name ?: initialChannelName.ifBlank { "Channel" },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        )

        when {
            state.isLoadingChannel && channel == null -> {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            state.error != null && channel == null -> {
                Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(state.error ?: "Unable to load channel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { viewModel.loadChannel() }) { Text("Retry") }
                    }
                }
            }
            else -> {
                val videoItems = state.items.filterIsInstance<SearchResultItem.Video>().map { it.item }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = bottomPadding + 20.dp)
                ) {
                    // Banner + Header
                    if (channel != null) {
                        item {
                            if (channel.bannerUrl.isNotBlank()) {
                                AsyncImage(
                                    model = channel.bannerUrl,
                                    contentDescription = "Channel banner",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(124.dp)
                                        .padding(horizontal = 12.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                )
                                Spacer(Modifier.height(12.dp))
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = channel.avatarUrl,
                                    contentDescription = channel.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = channel.name,
                                            style = MaterialTheme.typography.titleLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (channel.isVerified) {
                                            Spacer(Modifier.width(6.dp))
                                            Icon(
                                                imageVector = Icons.Filled.Verified,
                                                contentDescription = "Verified",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    val subText = Formatters.formatSubscribers(channel.subscriberCount)
                                    if (subText.isNotEmpty()) {
                                        Text(
                                            text = subText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Button(
                                    onClick = {
                                        onToggleSubscribe(
                                            channel.channelId,
                                            channel.name,
                                            channel.url,
                                            channel.avatarUrl,
                                            channel.subscriberCount
                                        )
                                    },
                                    colors = if (isSubscribed) {
                                        ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            contentColor = MaterialTheme.colorScheme.onSurface
                                        )
                                    } else {
                                        ButtonDefaults.buttonColors()
                                    },
                                    modifier = Modifier.testTag("channel_subscribe_button")
                                ) {
                                    Text(if (isSubscribed) "Subscribed" else "Subscribe")
                                }
                            }
                            if (channel.description.isNotBlank()) {
                                Text(
                                    text = channel.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    // Tabs
                    if (state.tabs.isNotEmpty()) {
                        item {
                            PrimaryScrollableTabRow(
                                selectedTabIndex = state.selectedTabIndex.coerceIn(0, state.tabs.lastIndex),
                                containerColor = MaterialTheme.colorScheme.background,
                                edgePadding = 12.dp
                            ) {
                                state.tabs.forEachIndexed { idx, tab ->
                                    Tab(
                                        selected = state.selectedTabIndex == idx,
                                        onClick = { viewModel.selectTab(idx) },
                                        text = { Text(tab.title) },
                                        modifier = Modifier.testTag("channel_tab_$idx")
                                    )
                                }
                            }
                        }
                    }

                    if (state.isLoadingTab && state.items.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(40.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = state.items,
                            key = { idx, item ->
                                when (item) {
                                    is SearchResultItem.Video -> "v_${item.item.videoId}_$idx"
                                    is SearchResultItem.Playlist -> "p_${item.item.id}_$idx"
                                    is SearchResultItem.Channel -> "c_${item.item.channelId}_$idx"
                                }
                            }
                        ) { idx, entry ->
                            if (idx >= state.items.lastIndex - 3 && state.nextPage != null && !state.isLoadingTab) {
                                LaunchedEffect(idx) {
                                    viewModel.loadMoreTabItems()
                                }
                            }
                            when (entry) {
                                is SearchResultItem.Video -> {
                                    VideoCard(
                                        video = entry.item,
                                        compactHorizontal = true,
                                        onClick = { onPlayVideo(entry.item, videoItems) },
                                        onWatchLaterClick = { onWatchLater(entry.item) },
                                        onAddToPlaylistClick = { onAddToPlaylist(entry.item) },
                                        onDownloadClick = { onDownload(entry.item) }
                                    )
                                }
                                is SearchResultItem.Playlist -> {
                                    ListItem(
                                        headlineContent = { Text(entry.item.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                        supportingContent = { Text("${entry.item.streamCount} videos") },
                                        leadingContent = {
                                            Box(
                                                modifier = Modifier
                                                    .size(width = 112.dp, height = 64.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (entry.item.thumbnailUrl.isNotBlank()) {
                                                    AsyncImage(
                                                        model = entry.item.thumbnailUrl,
                                                        contentDescription = entry.item.title,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                } else {
                                                    Icon(Icons.Outlined.PlaylistPlay, contentDescription = null)
                                                }
                                            }
                                        },
                                        modifier = Modifier.clickable { onOpenPlaylist(entry.item) }
                                    )
                                }
                                is SearchResultItem.Channel -> Unit
                            }
                        }
                        if (state.isLoadingTab && state.items.isNotEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(26.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
