package com.aistudio.newtube

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.aistudio.newtube.data.extractor.YouTubeRepository
import com.aistudio.newtube.data.local.DownloadStatus
import com.aistudio.newtube.di.AppContainer
import com.aistudio.newtube.domain.model.StartupPage
import com.aistudio.newtube.domain.model.VideoItem
import com.aistudio.newtube.ui.components.DownloadOptionsSheet
import com.aistudio.newtube.ui.components.PlaylistPickerDialog
import com.aistudio.newtube.ui.navigation.AccountRoute
import com.aistudio.newtube.ui.navigation.ChannelRoute
import com.aistudio.newtube.ui.navigation.DownloadsRoute
import com.aistudio.newtube.ui.navigation.HomeRoute
import com.aistudio.newtube.ui.navigation.LibraryRoute
import com.aistudio.newtube.ui.navigation.PlaylistRoute
import com.aistudio.newtube.ui.navigation.SearchRoute
import com.aistudio.newtube.ui.navigation.SettingsRoute
import com.aistudio.newtube.ui.navigation.SubscriptionsRoute
import com.aistudio.newtube.ui.screens.AccountScreen
import com.aistudio.newtube.ui.screens.ChannelScreen
import com.aistudio.newtube.ui.screens.DownloadsScreen
import com.aistudio.newtube.ui.screens.HomeScreen
import com.aistudio.newtube.ui.screens.LibraryScreen
import com.aistudio.newtube.ui.screens.PlayerOverlay
import com.aistudio.newtube.ui.screens.PlaylistScreen
import com.aistudio.newtube.ui.screens.SearchScreen
import com.aistudio.newtube.ui.screens.SettingsScreen
import com.aistudio.newtube.ui.screens.SubscriptionsScreen
import com.aistudio.newtube.ui.theme.NewTubeTheme
import com.aistudio.newtube.ui.viewmodels.AccountViewModel
import com.aistudio.newtube.ui.viewmodels.ChannelViewModel
import com.aistudio.newtube.ui.viewmodels.HomeViewModel
import com.aistudio.newtube.ui.viewmodels.LibraryViewModel
import com.aistudio.newtube.ui.viewmodels.MainViewModel
import com.aistudio.newtube.ui.viewmodels.PlaylistViewModel
import com.aistudio.newtube.ui.viewmodels.SearchViewModel
import com.aistudio.newtube.ui.viewmodels.SettingsViewModel
import com.aistudio.newtube.ui.viewmodels.SubscriptionsViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class MainActivity : ComponentActivity() {

    private lateinit var container: AppContainer
    private var inPipModeState by mutableStateOf(false)

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        container = (application as NewTubeApplication).appContainer

        val initialStartupPage = runBlocking { container.settingsDataStore.settings.first().startupPage }
        handleIncomingIntent(intent)

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val mainViewModel: MainViewModel = viewModel(factory = MainViewModel.factory(container))
            val settings by mainViewModel.settings.collectAsStateWithLifecycle()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { _ -> }
                LaunchedEffect(Unit) {
                    if (ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
                val storageLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { _ -> }
                LaunchedEffect(Unit) {
                    if (ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.WRITE_EXTERNAL_STORAGE
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        storageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    }
                }
            }

            NewTubeTheme(themeMode = settings.themeMode) {
                SuiiTubeRootApp(
                    container = container,
                    mainViewModel = mainViewModel,
                    initialStartupPage = initialStartupPage,
                    widthSizeClass = windowSizeClass.widthSizeClass,
                    inPipMode = inPipModeState,
                    onRequestPip = { tryEnterPipMode() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        container.playbackManager.onAppBackgroundChanged(inBackground = false, inPipMode = inPipModeState)
    }

    override fun onStop() {
        super.onStop()
        val pipNow = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) isInPictureInPictureMode else false
        container.playbackManager.onAppBackgroundChanged(inBackground = true, inPipMode = pipNow)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val pState = container.playbackManager.uiState.value
        if (pState.isPlaying && pState.isPlayerExpanded && !pState.isAudioOnlyMode) {
            tryEnterPipMode()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPipModeState = isInPictureInPictureMode
    }

    private fun tryEnterPipMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            }
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val dataUrl = intent?.data?.toString() ?: return
        val videoId = YouTubeRepository.extractVideoId(dataUrl)
            .takeIf { it.isNotBlank() && !it.startsWith("http") } ?: return
        val item = VideoItem(
            videoId = videoId,
            url = YouTubeRepository.normalizeVideoUrl(videoId),
            title = "Loading video...",
            channelName = ""
        )
        container.playbackManager.playVideo(item, listOf(item), expandPlayer = true)
    }
}

private data class TopTabItem(
    val label: String,
    val route: Any,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
private fun SuiiTubeRootApp(
    container: AppContainer,
    mainViewModel: MainViewModel,
    initialStartupPage: StartupPage,
    widthSizeClass: WindowWidthSizeClass,
    inPipMode: Boolean,
    onRequestPip: () -> Unit
) {
    val navController = rememberNavController()
    val playerState by mainViewModel.playerState.collectAsStateWithLifecycle()
    val settings by mainViewModel.settings.collectAsStateWithLifecycle()
    val playlists by mainViewModel.playlists.collectAsStateWithLifecycle()
    val subscriptions by mainViewModel.subscriptions.collectAsStateWithLifecycle()
    val likedVideos by mainViewModel.likedVideos.collectAsStateWithLifecycle()
    val downloads by mainViewModel.downloads.collectAsStateWithLifecycle()
    val playlistPickerVideo by mainViewModel.playlistPickerVideo.collectAsStateWithLifecycle()
    val downloadSheet by mainViewModel.downloadSheet.collectAsStateWithLifecycle()
    val commentsState by mainViewModel.commentsState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    LaunchedEffect(Unit) {
        mainViewModel.toastMessages.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val startDestination: Any = remember(initialStartupPage) {
        when (initialStartupPage) {
            StartupPage.HOME -> HomeRoute
            StartupPage.SEARCH -> SearchRoute
            StartupPage.DOWNLOADS -> DownloadsRoute
            StartupPage.ACCOUNT -> AccountRoute
        }
    }

    val topTabs = remember {
        listOf(
            TopTabItem("Home", HomeRoute, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
            TopTabItem("Search", SearchRoute, Icons.Filled.Search, Icons.Outlined.Search, "nav_search"),
            TopTabItem("Downloads", DownloadsRoute, Icons.Filled.Download, Icons.Outlined.Download, "nav_downloads"),
            TopTabItem("Account", AccountRoute, Icons.Filled.AccountCircle, Icons.Outlined.AccountCircle, "nav_account")
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = navBackStackEntry?.destination
    val useRail = widthSizeClass != WindowWidthSizeClass.Compact
    val isTopLevelRoute = currentDest?.let { dest ->
        dest.hasRoute<HomeRoute>() ||
            dest.hasRoute<SearchRoute>() ||
            dest.hasRoute<DownloadsRoute>() ||
            dest.hasRoute<AccountRoute>()
    } ?: true

    val activeDownloadCount = downloads.count {
        it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED
    }

    val homeViewModel: HomeViewModel = viewModel(factory = HomeViewModel.factory(container))
    val searchViewModel: SearchViewModel = viewModel(factory = SearchViewModel.factory(container))
    val accountViewModel: AccountViewModel = viewModel(factory = AccountViewModel.factory(container))
    val subscriptionsViewModel: SubscriptionsViewModel = viewModel(factory = SubscriptionsViewModel.factory(container))
    val libraryViewModel: LibraryViewModel = viewModel(factory = LibraryViewModel.factory(container))
    val settingsViewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(container))

    val navigateToTopTab: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val showCompactBottomBar = !useRail && isTopLevelRoute && !playerState.isPlayerExpanded && !inPipMode

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail && isTopLevelRoute && !playerState.isPlayerExpanded && !inPipMode) {
                NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                    topTabs.forEach { tab ->
                        val selected = when (tab.route) {
                            HomeRoute -> currentDest?.hasRoute<HomeRoute>() == true
                            SearchRoute -> currentDest?.hasRoute<SearchRoute>() == true
                            DownloadsRoute -> currentDest?.hasRoute<DownloadsRoute>() == true
                            AccountRoute -> currentDest?.hasRoute<AccountRoute>() == true
                            else -> false
                        }
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateToTopTab(tab.route) },
                            icon = {
                                if (tab.route == DownloadsRoute && activeDownloadCount > 0) {
                                    BadgedBox(badge = { Badge { Text(activeDownloadCount.toString()) } }) {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                }
                            },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (showCompactBottomBar) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
                            topTabs.forEach { tab ->
                                val selected = when (tab.route) {
                                    HomeRoute -> currentDest?.hasRoute<HomeRoute>() == true
                                    SearchRoute -> currentDest?.hasRoute<SearchRoute>() == true
                                    DownloadsRoute -> currentDest?.hasRoute<DownloadsRoute>() == true
                                    AccountRoute -> currentDest?.hasRoute<AccountRoute>() == true
                                    else -> false
                                }
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTopTab(tab.route) },
                                    icon = {
                                        if (tab.route == DownloadsRoute && activeDownloadCount > 0) {
                                            BadgedBox(badge = { Badge { Text(activeDownloadCount.toString()) } }) {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label
                                                )
                                            }
                                        } else {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        }
                                    },
                                    label = { Text(tab.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                    ),
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                val miniPlayerExtra = if (playerState.hasActiveSession && !playerState.isPlayerExpanded) 68.dp else 0.dp

                NavHost(
                    navController = navController,
                    startDestination = startDestination,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    composable<HomeRoute> {
                        HomeScreen(
                            viewModel = homeViewModel,
                            isExpandedWidth = useRail,
                            onPlayVideo = { video, queue ->
                                mainViewModel.playbackManager.playVideo(video, queue, expandPlayer = true)
                            },
                            onOpenChannel = { url, name ->
                                navController.navigate(ChannelRoute(url, name))
                            },
                            onWatchLater = { mainViewModel.saveToWatchLater(it) },
                            onAddToPlaylist = { mainViewModel.openPlaylistPicker(it) },
                            onDownload = { mainViewModel.openDownloadSheet(it) },
                            onOpenSearch = { navigateToTopTab(SearchRoute) },
                            onOpenDownloads = { navigateToTopTab(DownloadsRoute) },
                            onOpenSettings = { navController.navigate(SettingsRoute) },
                            bottomPadding = miniPlayerExtra
                        )
                    }

                    composable<SearchRoute> {
                        SearchScreen(
                            viewModel = searchViewModel,
                            onPlayVideo = { video, queue ->
                                mainViewModel.playbackManager.playVideo(video, queue, expandPlayer = true)
                            },
                            onOpenChannel = { url, name ->
                                navController.navigate(ChannelRoute(url, name))
                            },
                            onOpenRemotePlaylist = { url, title ->
                                navController.navigate(
                                    PlaylistRoute(remotePlaylistUrl = url, title = title)
                                )
                            },
                            onWatchLater = { mainViewModel.saveToWatchLater(it) },
                            onAddToPlaylist = { mainViewModel.openPlaylistPicker(it) },
                            onDownload = { mainViewModel.openDownloadSheet(it) },
                            onBack = null,
                            bottomPadding = miniPlayerExtra
                        )
                    }

                    composable<DownloadsRoute> {
                        DownloadsScreen(
                            downloads = downloads,
                            onPlayOffline = { item ->
                                mainViewModel.playbackManager.playOfflineDownload(item)
                            },
                            onPause = { mainViewModel.pauseDownload(it) },
                            onResume = { mainViewModel.resumeDownload(it) },
                            onCancelOrDelete = { mainViewModel.cancelDownload(it) },
                            onBack = null,
                            bottomPadding = miniPlayerExtra
                        )
                    }

                    composable<AccountRoute> {
                        AccountScreen(
                            viewModel = accountViewModel,
                            onPlayVideo = { video, queue ->
                                mainViewModel.playbackManager.playVideo(video, queue, expandPlayer = true)
                            },
                            onOpenChannel = { url, name ->
                                navController.navigate(ChannelRoute(url, name))
                            },
                            onOpenLocalPlaylist = { id, name ->
                                navController.navigate(PlaylistRoute(localPlaylistId = id, title = name))
                            },
                            onOpenRemotePlaylist = { url, title ->
                                navController.navigate(
                                    PlaylistRoute(remotePlaylistUrl = url, title = title)
                                )
                            },
                            onOpenSubscriptionsManager = { navController.navigate(SubscriptionsRoute) },
                            onWatchLater = { mainViewModel.saveToWatchLater(it) },
                            onAddToPlaylist = { mainViewModel.openPlaylistPicker(it) },
                            onDownload = { mainViewModel.openDownloadSheet(it) },
                            onOpenSettings = { navController.navigate(SettingsRoute) },
                            bottomPadding = miniPlayerExtra
                        )
                    }

                    composable<SubscriptionsRoute> {
                        SubscriptionsScreen(
                            viewModel = subscriptionsViewModel,
                            onPlayVideo = { video, queue ->
                                mainViewModel.playbackManager.playVideo(video, queue, expandPlayer = true)
                            },
                            onOpenChannel = { url, name ->
                                navController.navigate(ChannelRoute(url, name))
                            },
                            onWatchLater = { mainViewModel.saveToWatchLater(it) },
                            onAddToPlaylist = { mainViewModel.openPlaylistPicker(it) },
                            onDownload = { mainViewModel.openDownloadSheet(it) },
                            onOpenSearch = { navigateToTopTab(SearchRoute) },
                            bottomPadding = miniPlayerExtra
                        )
                    }

                    composable<LibraryRoute> {
                        LibraryScreen(
                            viewModel = libraryViewModel,
                            onPlayVideo = { video, queue ->
                                mainViewModel.playbackManager.playVideo(video, queue, expandPlayer = true)
                            },
                            onOpenPlaylist = { id, name ->
                                navController.navigate(PlaylistRoute(localPlaylistId = id, title = name))
                            },
                            onOpenDownloads = { navigateToTopTab(DownloadsRoute) },
                            onOpenSettings = { navController.navigate(SettingsRoute) },
                            bottomPadding = miniPlayerExtra
                        )
                    }

                    composable<ChannelRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<ChannelRoute>()
                        val channelVm: ChannelViewModel = viewModel(
                            key = route.channelUrl,
                            factory = ChannelViewModel.factory(container, route.channelUrl)
                        )
                        val cState by channelVm.uiState.collectAsStateWithLifecycle()
                        val subId = cState.channel?.channelId ?: route.channelUrl
                        val isSubscribed = subscriptions.any { it.channelId == subId || it.channelUrl == route.channelUrl }
                        ChannelScreen(
                            viewModel = channelVm,
                            initialChannelName = route.channelName,
                            isSubscribed = isSubscribed,
                            onToggleSubscribe = { id, name, url, avatar, count ->
                                mainViewModel.toggleSubscribe(id, name, url, avatar, count)
                            },
                            onPlayVideo = { video, queue ->
                                mainViewModel.playbackManager.playVideo(video, queue, expandPlayer = true)
                            },
                            onOpenPlaylist = { summary ->
                                navController.navigate(
                                    PlaylistRoute(remotePlaylistUrl = summary.url, title = summary.title)
                                )
                            },
                            onWatchLater = { mainViewModel.saveToWatchLater(it) },
                            onAddToPlaylist = { mainViewModel.openPlaylistPicker(it) },
                            onDownload = { mainViewModel.openDownloadSheet(it) },
                            onBack = { navController.popBackStack() },
                            bottomPadding = miniPlayerExtra
                        )
                    }

                    composable<PlaylistRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<PlaylistRoute>()
                        val playlistVm: PlaylistViewModel = viewModel(
                            key = "${route.localPlaylistId}_${route.remotePlaylistUrl}",
                            factory = PlaylistViewModel.factory(
                                container,
                                route.localPlaylistId,
                                route.remotePlaylistUrl,
                                route.title
                            )
                        )
                        PlaylistScreen(
                            viewModel = playlistVm,
                            onPlayQueue = { video, queue ->
                                mainViewModel.playbackManager.playVideo(video, queue, expandPlayer = true)
                            },
                            onOpenChannel = { url, name ->
                                navController.navigate(ChannelRoute(url, name))
                            },
                            onWatchLater = { mainViewModel.saveToWatchLater(it) },
                            onAddToPlaylist = { mainViewModel.openPlaylistPicker(it) },
                            onDownload = { mainViewModel.openDownloadSheet(it) },
                            onBack = { navController.popBackStack() },
                            bottomPadding = miniPlayerExtra
                        )
                    }

                    composable<SettingsRoute> {
                        SettingsScreen(
                            viewModel = settingsViewModel,
                            onBack = { navController.popBackStack() },
                            bottomPadding = miniPlayerExtra
                        )
                    }
                }
            }
        }

        // Unified Persistent Mini-Player + Expanded Watch Sheet
        if (playerState.hasActiveSession) {
            val active = playerState.activeVideo
            val details = playerState.streamDetails
            val isLiked = active != null && likedVideos.any { it.videoId == active.videoId }
            val activeChannelId = details?.channelId?.takeIf { it.isNotBlank() } ?: active?.channelId.orEmpty()
            val activeChannelUrl = details?.channelUrl?.takeIf { it.isNotBlank() } ?: active?.channelUrl.orEmpty()
            val isSubscribed = subscriptions.any {
                (activeChannelId.isNotBlank() && it.channelId == activeChannelId) ||
                    (activeChannelUrl.isNotBlank() && it.channelUrl == activeChannelUrl)
            }

            PlayerOverlay(
                playbackManager = mainViewModel.playbackManager,
                state = playerState,
                commentsState = commentsState,
                appSettings = settings,
                bottomNavReservedDp = if (showCompactBottomBar) 80.dp else 0.dp,
                inPipMode = inPipMode,
                isLiked = isLiked,
                isSubscribed = isSubscribed,
                onEnterPip = onRequestPip,
                onToggleLike = { mainViewModel.toggleLike(it) },
                onToggleSubscribe = { id, name, url, avatar, subs ->
                    mainViewModel.toggleSubscribe(id, name, url, avatar, subs)
                },
                onWatchLater = { mainViewModel.saveToWatchLater(it) },
                onAddToPlaylist = { mainViewModel.openPlaylistPicker(it) },
                onDownload = { v -> mainViewModel.openDownloadSheet(v, details) },
                onOpenChannel = { url, name -> navController.navigate(ChannelRoute(url, name)) },
                onLoadComments = { url -> mainViewModel.loadComments(url) },
                onLoadMoreComments = { mainViewModel.loadMoreComments() },
                onUpdateSubtitleAppearance = { sizeSp, bgEnabled, style ->
                    settingsViewModel.setSubtitleTextSizeSp(sizeSp)
                    settingsViewModel.setSubtitleBackgroundEnabled(bgEnabled)
                    settingsViewModel.setSubtitleCaptionStyle(style)
                }
            )
        }

        // Global Playlist Picker Dialog
        playlistPickerVideo?.let { targetVideo ->
            PlaylistPickerDialog(
                playlists = playlists,
                onSelectPlaylist = { playlistId -> mainViewModel.addVideoToPlaylist(playlistId, targetVideo) },
                onCreatePlaylist = { name -> mainViewModel.createPlaylist(name) },
                onDismiss = { mainViewModel.dismissPlaylistPicker() }
            )
        }

        // Global Download Options Bottom Sheet
        downloadSheet.video?.let { targetVideo ->
            DownloadOptionsSheet(
                title = targetVideo.displayTitle,
                isLoading = downloadSheet.isLoading,
                error = downloadSheet.error,
                details = downloadSheet.details,
                defaultQualityHeight = settings.defaultDownloadQualityHeight,
                onStartDownload = { vOpt, aOpt, audioOnly ->
                    downloadSheet.details?.let { details ->
                        mainViewModel.enqueueDownload(details, vOpt, aOpt, audioOnly)
                    }
                },
                onDismiss = { mainViewModel.dismissDownloadSheet() }
            )
        }
    }
}
