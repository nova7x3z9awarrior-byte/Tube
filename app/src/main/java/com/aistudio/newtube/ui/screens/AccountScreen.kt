package com.aistudio.newtube.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.aistudio.newtube.auth.AccountSession
import com.aistudio.newtube.auth.MobileSignInActivity
import com.aistudio.newtube.auth.SignInFlowState
import com.aistudio.newtube.data.local.PlaylistEntity
import com.aistudio.newtube.domain.model.VideoItem
import com.aistudio.newtube.ui.components.VideoCard
import com.aistudio.newtube.ui.viewmodels.AccountSectionTab
import com.aistudio.newtube.ui.viewmodels.AccountViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    viewModel: AccountViewModel,
    onPlayVideo: (VideoItem, List<VideoItem>) -> Unit,
    onOpenChannel: (String, String) -> Unit,
    onOpenLocalPlaylist: (Long, String) -> Unit,
    onOpenRemotePlaylist: (String, String) -> Unit,
    onOpenSubscriptionsManager: () -> Unit,
    onWatchLater: (VideoItem) -> Unit,
    onAddToPlaylist: (VideoItem) -> Unit,
    onDownload: (VideoItem) -> Unit,
    onOpenSettings: () -> Unit,
    bottomPadding: Dp = 0.dp
) {
    val context = LocalContext.current
    val activeAccount by viewModel.activeAccount.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val signInState by viewModel.signInState.collectAsStateWithLifecycle()
    val hubState by viewModel.hubState.collectAsStateWithLifecycle()
    val localSubs by viewModel.localSubscriptions.collectAsStateWithLifecycle()
    val localHistory by viewModel.localHistory.collectAsStateWithLifecycle()
    val localPlaylists by viewModel.localPlaylists.collectAsStateWithLifecycle()

    var showSwitchAccountDialog by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }

    val launchMobileSignIn: () -> Unit = {
        context.startActivity(MobileSignInActivity.createIntent(context))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            ),
            title = { Text("Account", style = MaterialTheme.typography.titleLarge) },
            actions = {
                if (activeAccount != null) {
                    IconButton(
                        onClick = { viewModel.syncAccountFeeds() },
                        modifier = Modifier.testTag("account_sync_button")
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Sync account feeds")
                    }
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("account_settings_button")
                ) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                }
            }
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = bottomPadding + 24.dp)
        ) {
            item {
                AccountProfileAndSignInCard(
                    activeAccount = activeAccount,
                    accountCount = accounts.size,
                    signInState = signInState,
                    onStartSignIn = launchMobileSignIn,
                    onCancelSignIn = { viewModel.cancelSignIn() },
                    onOpenBrowser = { url -> viewModel.openSignInUrl(context, url) },
                    onCopyCode = { code ->
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Google Sign-In Code", code))
                        Toast.makeText(context, "Code $code copied", Toast.LENGTH_SHORT).show()
                    },
                    onSwitchAccount = { showSwitchAccountDialog = true },
                    onSignOut = { viewModel.signOut() }
                )
            }

            // Section selector chips
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(AccountSectionTab.entries) { tab ->
                        val selected = hubState.selectedTab == tab
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.selectTab(tab) },
                            label = { Text(tab.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("account_tab_${tab.name}")
                        )
                    }
                }
            }

            when (hubState.selectedTab) {
                AccountSectionTab.SUBSCRIPTIONS -> {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (activeAccount != null) "YouTube Subscriptions" else "Subscribed Channels (${localSubs.size})",
                                style = MaterialTheme.typography.titleMedium
                            )
                            TextButton(onClick = onOpenSubscriptionsManager) {
                                Text("Manage")
                            }
                        }
                    }

                    val subVideos = (hubState.remoteSubscriptionsFeed + hubState.localSubscriptionsFeed)
                        .distinctBy { it.videoId }
                    if (hubState.isSyncingAccountFeeds && subVideos.isEmpty()) {
                        item {
                            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    } else if (subVideos.isEmpty()) {
                        item {
                            EmptyAccountSectionCard(
                                icon = Icons.Outlined.Subscriptions,
                                title = "No subscription feed videos yet",
                                subtitle = "Sign in to YouTube or subscribe to channels to see their latest uploads here."
                            )
                        }
                    } else {
                        items(subVideos, key = { "asub_${it.videoId}" }) { video ->
                            VideoCard(
                                video = video,
                                onClick = { onPlayVideo(video, subVideos) },
                                onChannelClick = if (video.channelUrl.isNotBlank()) {
                                    { onOpenChannel(video.channelUrl, video.channelName) }
                                } else null,
                                onWatchLaterClick = { onWatchLater(video) },
                                onAddToPlaylistClick = { onAddToPlaylist(video) },
                                onDownloadClick = { onDownload(video) }
                            )
                        }
                    }
                }

                AccountSectionTab.HISTORY -> {
                    val mergedHistory = (hubState.remoteHistory + localHistory).distinctBy { it.videoId }
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Watch History", style = MaterialTheme.typography.titleMedium)
                            if (localHistory.isNotEmpty()) {
                                TextButton(onClick = { viewModel.clearLocalHistory() }) {
                                    Text("Clear local")
                                }
                            }
                        }
                    }
                    if (mergedHistory.isEmpty()) {
                        item {
                            EmptyAccountSectionCard(
                                icon = Icons.Outlined.History,
                                title = "No watch history yet",
                                subtitle = "Videos you watch will appear here for quick resuming."
                            )
                        }
                    } else {
                        items(mergedHistory, key = { "ahist_${it.videoId}" }) { video ->
                            VideoCard(
                                video = video,
                                compactHorizontal = true,
                                onClick = { onPlayVideo(video, mergedHistory) },
                                onChannelClick = if (video.channelUrl.isNotBlank()) {
                                    { onOpenChannel(video.channelUrl, video.channelName) }
                                } else null,
                                onWatchLaterClick = { onWatchLater(video) },
                                onAddToPlaylistClick = { onAddToPlaylist(video) },
                                onDownloadClick = { onDownload(video) }
                            )
                        }
                    }
                }

                AccountSectionTab.WATCH_LATER -> {
                    val watchLaterLocal = localPlaylists.firstOrNull { it.systemKey == PlaylistEntity.KEY_WATCH_LATER }
                    val remoteWl = hubState.remoteWatchLater
                    if (watchLaterLocal != null) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                                    .clickable { onOpenLocalPlaylist(watchLaterLocal.id, watchLaterLocal.name) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Outlined.WatchLater, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Saved Watch Later", style = MaterialTheme.typography.titleSmall)
                                        Text("Open your device Watch Later queue", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null)
                                }
                            }
                        }
                    }
                    if (remoteWl.isNotEmpty()) {
                        items(remoteWl, key = { "rwl_${it.videoId}" }) { video ->
                            VideoCard(
                                video = video,
                                compactHorizontal = true,
                                onClick = { onPlayVideo(video, remoteWl) },
                                onChannelClick = if (video.channelUrl.isNotBlank()) {
                                    { onOpenChannel(video.channelUrl, video.channelName) }
                                } else null,
                                onWatchLaterClick = { onWatchLater(video) },
                                onAddToPlaylistClick = { onAddToPlaylist(video) },
                                onDownloadClick = { onDownload(video) }
                            )
                        }
                    } else if (activeAccount == null && watchLaterLocal == null) {
                        item {
                            EmptyAccountSectionCard(
                                icon = Icons.Outlined.WatchLater,
                                title = "Watch Later is empty",
                                subtitle = "Tap the menu on any video to save it to Watch Later."
                            )
                        }
                    }
                }

                AccountSectionTab.PLAYLISTS -> {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Playlists", style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = { showCreatePlaylistDialog = true }) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("New playlist")
                            }
                        }
                    }

                    items(localPlaylists, key = { "lpl_${it.id}" }) { playlist ->
                        ListItem(
                            headlineContent = { Text(playlist.name) },
                            supportingContent = { Text(if (playlist.isSystem) "Built-in playlist" else playlist.description.ifBlank { "Device playlist" }) },
                            leadingContent = {
                                Icon(Icons.AutoMirrored.Outlined.PlaylistPlay, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            },
                            trailingContent = {
                                if (!playlist.isSystem) {
                                    IconButton(onClick = { viewModel.deletePlaylist(playlist.id) }) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete playlist")
                                    }
                                }
                            },
                            modifier = Modifier.clickable { onOpenLocalPlaylist(playlist.id, playlist.name) }
                        )
                    }

                    if (hubState.remotePlaylists.isNotEmpty()) {
                        item {
                            Text(
                                text = "YouTube Account Playlists",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                        items(hubState.remotePlaylists, key = { "rpl_${it.id}" }) { pl ->
                            ListItem(
                                headlineContent = { Text(pl.title) },
                                supportingContent = { Text("${pl.streamCount} videos") },
                                leadingContent = {
                                    Icon(Icons.AutoMirrored.Outlined.PlaylistPlay, contentDescription = null)
                                },
                                modifier = Modifier.clickable { onOpenRemotePlaylist(pl.url, pl.title) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSwitchAccountDialog) {
        AlertDialog(
            onDismissRequest = { showSwitchAccountDialog = false },
            title = { Text("Switch YouTube Account") },
            text = {
                Column {
                    accounts.forEach { acc ->
                        ListItem(
                            headlineContent = { Text(acc.channelName) },
                            supportingContent = { if (acc.handle.isNotBlank()) Text(acc.handle) },
                            leadingContent = {
                                AccountAvatar(acc.avatarUrl, acc.channelName, 36.dp)
                            },
                            modifier = Modifier.clickable {
                                viewModel.switchAccount(acc.accountId)
                                showSwitchAccountDialog = false
                            }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = {
                            showSwitchAccountDialog = false
                            launchMobileSignIn()
                        }
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Add another account")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSwitchAccountDialog = false }) { Text("Close") }
            }
        )
    }

    if (showCreatePlaylistDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            title = { Text("New Playlist") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Playlist name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        viewModel.createPlaylist(name)
                        showCreatePlaylistDialog = false
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AccountProfileAndSignInCard(
    activeAccount: AccountSession?,
    accountCount: Int,
    signInState: SignInFlowState,
    onStartSignIn: () -> Unit,
    onCancelSignIn: () -> Unit,
    onOpenBrowser: (String) -> Unit,
    onCopyCode: (String) -> Unit,
    onSwitchAccount: () -> Unit,
    onSignOut: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (activeAccount != null && signInState !is SignInFlowState.WaitingForUser && signInState !is SignInFlowState.RequestingCode) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AccountAvatar(activeAccount.avatarUrl, activeAccount.channelName, 54.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeAccount.channelName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (activeAccount.handle.isNotBlank()) {
                            Text(
                                text = activeAccount.handle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "Signed in via YouTube Device Auth",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = if (accountCount > 1) onSwitchAccount else onStartSignIn,
                        modifier = Modifier.weight(1f).testTag("account_switch_button")
                    ) {
                        Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (accountCount > 1) "Switch" else "Add Account")
                    }
                    Button(
                        onClick = onSignOut,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.weight(1f).testTag("account_sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sign Out")
                    }
                }
            } else {
                when (signInState) {
                    SignInFlowState.RequestingCode -> {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(12.dp))
                            Text("Requesting YouTube activation code...")
                        }
                    }
                    is SignInFlowState.WaitingForUser -> {
                        Text("YouTube Device-Code Sign-In", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Tap Continue to approve access on Google, then return to SUII TUBE.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = signInState.userCode,
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        letterSpacing = 3.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                IconButton(onClick = { onCopyCode(signInState.userCode) }) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy activation code")
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Code expires in ${signInState.remainingSeconds / 60}m ${signInState.remainingSeconds % 60}s • Waiting for approval...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    onCopyCode(signInState.userCode)
                                    onOpenBrowser(signInState.verificationUrl)
                                },
                                modifier = Modifier.weight(1f).testTag("account_continue_google_button")
                            ) {
                                Icon(Icons.Outlined.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Continue")
                            }
                            OutlinedButton(onClick = onCancelSignIn) {
                                Text("Cancel")
                            }
                        }
                    }
                    is SignInFlowState.Error -> {
                        Text("Sign-In Issue", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(4.dp))
                        Text(signInState.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = onStartSignIn, modifier = Modifier.fillMaxWidth()) {
                            Text("Try Again")
                        }
                    }
                    else -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.size(50.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.AccountCircle, contentDescription = null, modifier = Modifier.size(30.dp))
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Sign in to YouTube", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Sync personalized Home, Subscriptions, Watch History, Watch Later, and Playlists.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = onStartSignIn,
                            modifier = Modifier.fillMaxWidth().testTag("account_sign_in_button")
                        ) {
                            Text("Sign In")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountAvatar(url: String, name: String, size: Dp) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.size(size)
    ) {
        if (url.isNotBlank()) {
            AsyncImage(
                model = url,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape)
            )
        } else {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = name.take(1).uppercase().ifBlank { "Y" },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun EmptyAccountSectionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(38.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
