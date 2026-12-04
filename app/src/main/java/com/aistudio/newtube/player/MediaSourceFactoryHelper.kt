package com.aistudio.newtube.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.source.SingleSampleMediaSource
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.aistudio.newtube.data.local.DownloadEntity
import com.aistudio.newtube.data.network.OkHttpDownloader
import com.aistudio.newtube.domain.model.AudioStreamOption
import com.aistudio.newtube.domain.model.StreamDetails
import com.aistudio.newtube.domain.model.SubtitleOption
import com.aistudio.newtube.domain.model.VideoStreamOption
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.min

@OptIn(UnstableApi::class)
class MediaSourceFactoryHelper(
    private val context: Context,
    baseClient: OkHttpClient
) {
    val bandwidthMeter: DefaultBandwidthMeter by lazy {
        DefaultBandwidthMeter.Builder(context.applicationContext).build()
    }

    private val streamingClient: OkHttpClient = baseClient.newBuilder()
        .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
        .retryOnConnectionFailure(true)
        .build()

    private val loadErrorPolicy: LoadErrorHandlingPolicy = object : DefaultLoadErrorHandlingPolicy(5) {
        override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
            val code = (loadErrorInfo.exception as? androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException)?.responseCode
            // Don't waste retries on 403/410 expired URLs so PlaybackManager refreshes them promptly
            if (code == 403 || code == 410 || code == 404) return C.TIME_UNSET
            return min((loadErrorInfo.errorCount * 1000L), 5000L)
        }
    }

    private val httpFactory: OkHttpDataSource.Factory
        get() = OkHttpDataSource.Factory(streamingClient)
            .setUserAgent(OkHttpDownloader.USER_AGENT)
            .setTransferListener(bandwidthMeter)
            .setDefaultRequestProperties(
                mapOf(
                    "Origin" to "https://www.youtube.com",
                    "Referer" to "https://www.youtube.com/"
                )
            )

    private val localAndHttpFactory: DefaultDataSource.Factory
        get() = DefaultDataSource.Factory(context, httpFactory)

    fun buildOfflineMediaSource(download: DownloadEntity): MediaSource? {
        val publicUriStr = download.publicContentUri
        if (!publicUriStr.isNullOrBlank()) {
            val uri = Uri.parse(publicUriStr)
            val exists = runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
            }.getOrDefault(false)
            if (exists) {
                val item = MediaItem.Builder()
                    .setUri(uri)
                    .setMediaId(download.videoId)
                    .build()
                return ProgressiveMediaSource.Factory(localAndHttpFactory).createMediaSource(item)
            }
        }

        val outputPath = download.outputFilePath
        if (!outputPath.isNullOrBlank() && File(outputPath).exists()) {
            val item = MediaItem.Builder()
                .setUri(Uri.fromFile(File(outputPath)))
                .setMediaId(download.videoId)
                .build()
            return ProgressiveMediaSource.Factory(localAndHttpFactory).createMediaSource(item)
        }

        val vPath = download.videoFilePath
        val aPath = download.audioFilePath
        val vExists = !vPath.isNullOrBlank() && File(vPath).exists()
        val aExists = !aPath.isNullOrBlank() && File(aPath).exists()

        return when {
            vExists && aExists -> {
                val videoSrc = ProgressiveMediaSource.Factory(localAndHttpFactory)
                    .createMediaSource(MediaItem.fromUri(Uri.fromFile(File(vPath!!))))
                val audioSrc = ProgressiveMediaSource.Factory(localAndHttpFactory)
                    .createMediaSource(MediaItem.fromUri(Uri.fromFile(File(aPath!!))))
                MergingMediaSource(true, videoSrc, audioSrc)
            }
            aExists -> {
                ProgressiveMediaSource.Factory(localAndHttpFactory)
                    .createMediaSource(MediaItem.fromUri(Uri.fromFile(File(aPath!!))))
            }
            vExists -> {
                ProgressiveMediaSource.Factory(localAndHttpFactory)
                    .createMediaSource(MediaItem.fromUri(Uri.fromFile(File(vPath!!))))
            }
            else -> null
        }
    }

    fun buildOnlineMediaSource(
        details: StreamDetails,
        selectedVideo: VideoStreamOption?,
        selectedAudio: AudioStreamOption?,
        selectedSubtitle: SubtitleOption?,
        audioOnly: Boolean,
        autoAbr: Boolean = false
    ): MediaSource? {
        val subtitleSource = selectedSubtitle?.let { sub ->
            val mime = when {
                sub.mimeType.contains("ttml", ignoreCase = true) -> MimeTypes.APPLICATION_TTML
                sub.mimeType.contains("srt", ignoreCase = true) -> MimeTypes.APPLICATION_SUBRIP
                else -> MimeTypes.TEXT_VTT
            }
            val subConfig = MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.url))
                .setMimeType(mime)
                .setLanguage(sub.languageCode)
                .setLabel(sub.displayName)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            SingleSampleMediaSource.Factory(httpFactory)
                .setLoadErrorHandlingPolicy(loadErrorPolicy)
                .createMediaSource(subConfig, C.TIME_UNSET)
        }

        val primarySource: MediaSource? = when {
            audioOnly && selectedAudio != null -> {
                ProgressiveMediaSource.Factory(httpFactory)
                    .setLoadErrorHandlingPolicy(loadErrorPolicy)
                    .createMediaSource(MediaItem.fromUri(selectedAudio.url))
            }
            details.isLive && !details.hlsManifestUrl.isNullOrBlank() -> {
                HlsMediaSource.Factory(httpFactory)
                    .setLoadErrorHandlingPolicy(loadErrorPolicy)
                    .createMediaSource(MediaItem.fromUri(details.hlsManifestUrl))
            }
            autoAbr && !details.dashManifestUrl.isNullOrBlank() -> {
                DashMediaSource.Factory(httpFactory)
                    .setLoadErrorHandlingPolicy(loadErrorPolicy)
                    .createMediaSource(MediaItem.fromUri(details.dashManifestUrl))
            }
            autoAbr && !details.hlsManifestUrl.isNullOrBlank() -> {
                HlsMediaSource.Factory(httpFactory)
                    .setLoadErrorHandlingPolicy(loadErrorPolicy)
                    .createMediaSource(MediaItem.fromUri(details.hlsManifestUrl))
            }
            selectedVideo != null && !selectedVideo.isVideoOnly -> {
                ProgressiveMediaSource.Factory(httpFactory)
                    .setLoadErrorHandlingPolicy(loadErrorPolicy)
                    .createMediaSource(MediaItem.fromUri(selectedVideo.url))
            }
            selectedVideo != null && selectedVideo.isVideoOnly && selectedAudio != null -> {
                val videoSrc = ProgressiveMediaSource.Factory(httpFactory)
                    .setLoadErrorHandlingPolicy(loadErrorPolicy)
                    .createMediaSource(MediaItem.fromUri(selectedVideo.url))
                val audioSrc = ProgressiveMediaSource.Factory(httpFactory)
                    .setLoadErrorHandlingPolicy(loadErrorPolicy)
                    .createMediaSource(MediaItem.fromUri(selectedAudio.url))
                MergingMediaSource(true, videoSrc, audioSrc)
            }
            !details.hlsManifestUrl.isNullOrBlank() -> {
                HlsMediaSource.Factory(httpFactory)
                    .setLoadErrorHandlingPolicy(loadErrorPolicy)
                    .createMediaSource(MediaItem.fromUri(details.hlsManifestUrl))
            }
            !details.dashManifestUrl.isNullOrBlank() -> {
                DashMediaSource.Factory(httpFactory)
                    .setLoadErrorHandlingPolicy(loadErrorPolicy)
                    .createMediaSource(MediaItem.fromUri(details.dashManifestUrl))
            }
            selectedAudio != null -> {
                ProgressiveMediaSource.Factory(httpFactory)
                    .setLoadErrorHandlingPolicy(loadErrorPolicy)
                    .createMediaSource(MediaItem.fromUri(selectedAudio.url))
            }
            else -> null
        }

        return when {
            primarySource == null -> null
            subtitleSource != null -> MergingMediaSource(primarySource, subtitleSource)
            else -> primarySource
        }
    }
}
