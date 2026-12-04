package com.aistudio.newtube

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aistudio.newtube.auth.AccountSession
import com.aistudio.newtube.auth.AccountSessionStore
import com.aistudio.newtube.auth.SignInService
import com.aistudio.newtube.data.extractor.CodecCompatibility
import com.aistudio.newtube.data.extractor.YouTubeRepository
import com.aistudio.newtube.data.local.NewTubeDatabase
import com.aistudio.newtube.data.local.PlaylistEntity
import com.aistudio.newtube.data.local.PlaylistVideoEntity
import com.aistudio.newtube.data.local.SubscriptionEntity
import com.aistudio.newtube.data.local.WatchHistoryEntity
import com.aistudio.newtube.data.preferences.SettingsDataStore
import com.aistudio.newtube.domain.model.AudioStreamOption
import com.aistudio.newtube.domain.model.StreamDetails
import com.aistudio.newtube.domain.model.ThemeMode
import com.aistudio.newtube.domain.model.VideoStreamOption
import com.aistudio.newtube.downloads.DownloadStorage
import com.aistudio.newtube.downloads.MediaMuxerHelper
import com.aistudio.newtube.ui.utils.Formatters
import com.aistudio.newtube.ui.viewmodels.HomeCategory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NewTubeUnitTests {

    private lateinit var context: Context
    private lateinit var database: NewTubeDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, NewTubeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        database.close()
    }

    @Test
    fun `formatters output expected human readable values`() {
        assertEquals("1:05", Formatters.formatDuration(65))
        assertEquals("1:01:05", Formatters.formatDuration(3665))
        assertEquals("1.5M views", Formatters.formatViews(1_500_000))
        assertEquals("2.4K views", Formatters.formatViews(2_400))
        assertEquals("1.25M subscribers", Formatters.formatSubscribers(1_250_000))
        assertEquals("2.0 MB", Formatters.formatFileSize(2L * 1024L * 1024L))
        assertEquals("1m 30s left", Formatters.formatEta(90))
    }

    @Test
    fun `youtube repository extracts video IDs from watch short and shorts URLs`() {
        assertEquals(
            "dQw4w9WgXcQ",
            YouTubeRepository.extractVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        )
        assertEquals(
            "dQw4w9WgXcQ",
            YouTubeRepository.extractVideoId("https://youtu.be/dQw4w9WgXcQ?t=42")
        )
        assertEquals(
            "abc123XYZ99",
            YouTubeRepository.extractVideoId("https://youtube.com/shorts/abc123XYZ99")
        )
        assertEquals(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            YouTubeRepository.normalizeVideoUrl("dQw4w9WgXcQ")
        )
    }

    @Test
    fun `codec compatibility normalizes standard codecs`() {
        assertEquals("video/avc", CodecCompatibility.normalizeMimeType("avc1.64002a", "video/mp4"))
        assertEquals("video/x-vnd.on2.vp9", CodecCompatibility.normalizeMimeType("vp09.00.41.08", "video/webm"))
        assertEquals("video/hevc", CodecCompatibility.normalizeMimeType("hev1.1.6.L120", "video/mp4"))
        assertEquals("video/av01", CodecCompatibility.normalizeMimeType("av01.0.08M.08", "video/mp4"))
    }

    @Test
    fun `home categories contain Home and exclude Trending and Shorts`() {
        val labels = HomeCategory.entries.map { it.label }
        assertTrue(labels.contains("Home"))
        assertFalse(labels.any { it.equals("Trending", ignoreCase = true) })
        assertFalse(labels.any { it.equals("Shorts", ignoreCase = true) })
    }

    @Test
    fun `download storage targets Suii-Tubee public directories and resolves mime types`() {
        assertEquals("Movies/Suii-Tubee/", DownloadStorage.getPublicFolderDisplayLabel(isAudioOnly = false))
        assertEquals("Music/Suii-Tubee/", DownloadStorage.getPublicFolderDisplayLabel(isAudioOnly = true))
        assertEquals("video/mp4" to "mp4", DownloadStorage.resolveMimeAndExtension("MPEG_4", isAudioOnly = false))
        assertEquals("audio/mp4" to "m4a", DownloadStorage.resolveMimeAndExtension("M4A", isAudioOnly = true))
        assertEquals("video/webm" to "webm", DownloadStorage.resolveMimeAndExtension("WEBM", isAudioOnly = false))
    }

    @Test
    fun `media muxer helper pairs mux-compatible video and audio streams`() {
        val avc1080 = VideoStreamOption(
            id = "137", url = "https://example.com/v1080", resolution = "1080p",
            height = 1080, fps = 30, codecLabel = "avc1.640028", mimeType = "video/mp4",
            formatName = "MPEG_4", bitrate = 2_000_000, isVideoOnly = true
        )
        val vp91080 = VideoStreamOption(
            id = "248", url = "https://example.com/vp9", resolution = "1080p",
            height = 1080, fps = 30, codecLabel = "vp9", mimeType = "video/webm",
            formatName = "WEBM", bitrate = 1_800_000, isVideoOnly = true
        )
        val aacAudio = AudioStreamOption(
            id = "140", url = "https://example.com/a140", codecLabel = "mp4a.40.2",
            formatName = "M4A", bitrate = 128
        )
        val opusAudio = AudioStreamOption(
            id = "251", url = "https://example.com/a251", codecLabel = "opus",
            formatName = "WEBM", bitrate = 160
        )
        val details = StreamDetails(
            videoId = "abc", url = "https://youtube.com/watch?v=abc", title = "Test",
            description = "", channelName = "Ch", channelId = "c1", channelUrl = "",
            channelAvatarUrl = "", subscriberCount = 0, thumbnailUrl = "", viewCount = 100,
            likeCount = 10, uploadDateText = "", durationSeconds = 120, isLive = false, isShorts = false,
            videoOnlyStreams = listOf(vp91080, avc1080),
            audioStreams = listOf(opusAudio, aacAudio)
        )

        val pickedVideo = MediaMuxerHelper.selectBestDownloadableVideo(
            details.videoOnlyStreams + details.muxedStreams,
            details.audioStreams,
            1080
        )
        assertNotNull(pickedVideo)
        assertEquals("137", pickedVideo?.id)

        val pairedAudio = MediaMuxerHelper.selectCompatibleAudioForVideo(pickedVideo!!, details.audioStreams)
        assertNotNull(pairedAudio)
        assertEquals("140", pairedAudio?.id)
    }

    @Test
    fun `account session store persists and clears snapshots safely`() {
        val store = AccountSessionStore(context)
        val acc = AccountSession(
            accountId = "acct_1",
            channelName = "Test Creator",
            handle = "@testcreator",
            avatarUrl = "",
            accessToken = "ya29.token",
            refreshToken = "1//refresh",
            expiresAtEpochMs = System.currentTimeMillis() + 3_600_000L
        )
        store.saveSnapshot(
            com.aistudio.newtube.auth.AccountStoreSnapshot(
                accounts = listOf(acc),
                activeAccountId = acc.accountId
            )
        )
        val loaded = store.loadSnapshot()
        assertEquals(acc.accountId, loaded.activeAccountId)
        assertEquals("Test Creator", loaded.accounts.first().channelName)

        val deviceId1 = store.getOrCreateDeviceId()
        val deviceId2 = store.getOrCreateDeviceId()
        assertTrue(deviceId1.isNotBlank())
        assertEquals(deviceId1, deviceId2)

        store.clearAll()
        assertEquals(null, store.loadSnapshot().activeAccountId)
    }

    @Test
    fun `signInService parses TV script urls and client config cleanly`() {
        val sampleHtml = """
            <html><head>
            <script id="base-js" src="/s/player/abc123/tv-player-ias.vflset/tv-player-ias.js"></script>
            </head></html>
        """.trimIndent()
        val urls = SignInService.extractTvScriptUrls(sampleHtml)
        assertEquals(1, urls.size)
        assertEquals("https://www.youtube.com/s/player/abc123/tv-player-ias.vflset/tv-player-ias.js", urls.first())

        val sampleScript = """
            var cfg = {clientId:"123456789012-fakeclientidexample.apps.googleusercontent.com",clientSecret:"FakeSecretValue1234567890ab"};
        """.trimIndent()
        val parsed = SignInService.extractTvOAuthCredentials(sampleScript)
        assertNotNull(parsed)
        assertEquals("123456789012-fakeclientidexample.apps.googleusercontent.com", parsed?.clientId)
        assertEquals("FakeSecretValue1234567890ab", parsed?.clientSecret)
    }

    @Test
    fun `room database persists watch history playlists and subscriptions`() = runBlocking {
        database.ensureSystemPlaylists()
        val playlists = database.playlistDao().observePlaylists().first()
        assertTrue(playlists.any { it.systemKey == PlaylistEntity.KEY_WATCH_LATER })
        assertTrue(playlists.any { it.systemKey == PlaylistEntity.KEY_LIKED_VIDEOS })

        val watchLaterId = playlists.first { it.systemKey == PlaylistEntity.KEY_WATCH_LATER }.id
        database.playlistDao().upsertVideo(
            PlaylistVideoEntity(
                playlistId = watchLaterId,
                videoId = "vid_1",
                url = "https://www.youtube.com/watch?v=vid_1",
                title = "Sample Video",
                channelName = "Sample Channel",
                channelId = "ch_1",
                channelUrl = "https://www.youtube.com/channel/ch_1",
                thumbnailUrl = "",
                durationSeconds = 120,
                viewCount = 500,
                uploadDateText = "Today",
                position = 0
            )
        )
        val savedVideos = database.playlistDao().observePlaylistVideos(watchLaterId).first()
        assertEquals(1, savedVideos.size)
        assertEquals("vid_1", savedVideos.first().videoId)

        database.watchHistoryDao().upsert(
            WatchHistoryEntity(
                videoId = "vid_1",
                url = "https://www.youtube.com/watch?v=vid_1",
                title = "Sample Video",
                channelName = "Sample Channel",
                channelId = "ch_1",
                channelUrl = "https://www.youtube.com/channel/ch_1",
                channelAvatarUrl = "",
                thumbnailUrl = "",
                durationSeconds = 120,
                viewCount = 500,
                uploadDateText = "Today",
                watchedPositionMs = 45_000L,
                totalDurationMs = 120_000L,
                lastWatchedAt = System.currentTimeMillis()
            )
        )
        val history = database.watchHistoryDao().observeAll().first()
        assertEquals(45_000L, history.first().watchedPositionMs)

        database.subscriptionDao().upsert(
            SubscriptionEntity(
                channelId = "ch_1",
                channelName = "Sample Channel",
                channelUrl = "https://www.youtube.com/channel/ch_1",
                avatarUrl = "",
                subscriberCount = 1000
            )
        )
        assertTrue(database.subscriptionDao().isSubscribed("ch_1"))
        database.subscriptionDao().delete("ch_1")
        assertFalse(database.subscriptionDao().isSubscribed("ch_1"))
    }

    @Test
    fun `settings datastore updates and resets preferences`() = runBlocking {
        val store = SettingsDataStore(context)
        store.setThemeMode(ThemeMode.LIGHT)
        store.setDefaultQualityHeight(1080)
        store.setWifiOnlyDownloads(true)

        val updated = store.settings.first()
        assertEquals(ThemeMode.LIGHT, updated.themeMode)
        assertEquals(1080, updated.defaultQualityHeight)
        assertTrue(updated.wifiOnlyDownloads)

        store.resetAll()
        val reset = store.settings.first()
        assertEquals(ThemeMode.DARK, reset.themeMode)
        assertEquals(720, reset.defaultQualityHeight)
        assertFalse(reset.wifiOnlyDownloads)
    }

    @Test
    fun `application name string resource matches Suii Tube`() {
        assertEquals("Suii Tube", context.getString(R.string.app_name))
    }
}
