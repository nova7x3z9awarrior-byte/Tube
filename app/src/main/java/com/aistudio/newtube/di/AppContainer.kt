package com.aistudio.newtube.di

import android.content.Context
import com.aistudio.newtube.auth.AccountSessionStore
import com.aistudio.newtube.auth.InnerTubeClient
import com.aistudio.newtube.auth.SignInService
import com.aistudio.newtube.auth.YouTubeAccountManager
import com.aistudio.newtube.data.extractor.YouTubeRepository
import com.aistudio.newtube.data.local.NewTubeDatabase
import com.aistudio.newtube.data.network.OkHttpDownloader
import com.aistudio.newtube.data.network.SponsorBlockAndDeArrowClient
import com.aistudio.newtube.data.preferences.SettingsDataStore
import com.aistudio.newtube.downloads.DownloadRepository
import com.aistudio.newtube.player.PlaybackManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val initScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val settingsDataStore = SettingsDataStore(appContext)
    val database = NewTubeDatabase.build(appContext)
    val downloader = OkHttpDownloader(appContext)
    val sponsorBlockClient = SponsorBlockAndDeArrowClient(downloader.okHttpClient)

    val accountSessionStore = AccountSessionStore(appContext)
    val signInService = SignInService(downloader.okHttpClient, accountSessionStore)
    val innerTubeClient = InnerTubeClient(downloader.okHttpClient)
    val accountManager = YouTubeAccountManager(
        context = appContext,
        sessionStore = accountSessionStore,
        signInService = signInService,
        innerTubeClient = innerTubeClient,
        errorLogDao = database.errorLogDao()
    )

    val youTubeRepository = YouTubeRepository(
        downloader = downloader,
        sponsorBlockClient = sponsorBlockClient,
        errorLogDao = database.errorLogDao()
    )

    val downloadRepository = DownloadRepository(
        context = appContext,
        downloadDao = database.downloadDao(),
        settingsDataStore = settingsDataStore
    )

    val playbackManager = PlaybackManager(
        context = appContext,
        repository = youTubeRepository,
        watchHistoryDao = database.watchHistoryDao(),
        downloadDao = database.downloadDao(),
        errorLogDao = database.errorLogDao(),
        settingsDataStore = settingsDataStore,
        downloader = downloader
    )

    init {
        initScope.launch {
            database.ensureSystemPlaylists()
            downloadRepository.recoverInterruptedDownloads()
            settingsDataStore.settings.collect { settings ->
                downloader.updateTimeout(settings.networkTimeoutSeconds)
                youTubeRepository.ensureInitialized(settings.languageCode, settings.countryCode)
            }
        }
    }
}
