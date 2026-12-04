package com.aistudio.newtube.downloads

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.aistudio.newtube.MainActivity
import com.aistudio.newtube.NewTubeApplication
import com.aistudio.newtube.R
import com.aistudio.newtube.data.local.DownloadDao
import com.aistudio.newtube.data.local.DownloadEntity
import com.aistudio.newtube.data.local.DownloadStatus
import com.aistudio.newtube.data.local.ErrorLogEntity
import com.aistudio.newtube.data.network.OkHttpDownloader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

class DownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private class ExpiredStreamUrlException(code: Int) : IllegalStateException("Stream URL expired (HTTP $code)")

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val downloadId = inputData.getString(KEY_DOWNLOAD_ID) ?: return@withContext Result.failure()
        val container = (applicationContext as NewTubeApplication).appContainer
        val dao = container.database.downloadDao()
        val errorDao = container.database.errorLogDao()
        val client = container.downloader.okHttpClient

        var record = dao.getById(downloadId) ?: return@withContext Result.failure()
        if (record.status == DownloadStatus.CANCELLED || record.status == DownloadStatus.PAUSED) {
            return@withContext Result.success()
        }

        ensureNotificationChannel()
        runCatching { setForeground(createForegroundInfo(record.title, 0)) }
        dao.updateStatus(downloadId, DownloadStatus.DOWNLOADING, null)

        val partDir = DownloadStorage.getPartDir(applicationContext)

        try {
            var refreshedAlready = false
            while (true) {
                try {
                    record = dao.getById(downloadId) ?: return@withContext Result.failure()
                    val videoPart = if (!record.isAudioOnly && !record.videoStreamUrl.isNullOrBlank()) {
                        File(partDir, "${record.id}_video.part")
                    } else null

                    val audioPart = if (!record.audioStreamUrl.isNullOrBlank()) {
                        File(partDir, "${record.id}_audio.part")
                    } else null

                    if (videoPart == null && audioPart == null) {
                        dao.updateStatus(downloadId, DownloadStatus.FAILED, "No downloadable stream URL available.")
                        return@withContext Result.failure()
                    }

                    val videoExpected = videoPart?.let { probeContentLength(client, record.videoStreamUrl!!) } ?: 0L
                    val audioExpected = audioPart?.let { probeContentLength(client, record.audioStreamUrl!!) } ?: 0L
                    val combinedTotal = (videoExpected + audioExpected).coerceAtLeast(0L)

                    var videoDone = 0L
                    if (videoPart != null) {
                        videoDone = downloadFileWithResume(
                            client = client,
                            url = record.videoStreamUrl!!,
                            partFile = videoPart,
                            alreadyCompletedBytes = 0L,
                            combinedTotalBytes = combinedTotal,
                            record = record,
                            dao = dao
                        )
                    }

                    if (audioPart != null) {
                        downloadFileWithResume(
                            client = client,
                            url = record.audioStreamUrl!!,
                            partFile = audioPart,
                            alreadyCompletedBytes = videoDone,
                            combinedTotalBytes = combinedTotal,
                            record = record,
                            dao = dao
                        )
                    }

                    // Merge and verify into temp file inside private cache before publishing to public storage
                    val tempMergedFile: File
                    val finalMime: String
                    val finalExt: String

                    if (videoPart != null && audioPart != null) {
                        val extAttempt = if (record.formatLabel.contains("WEBM", ignoreCase = true)) "webm" else "mp4"
                        val candidateOut = File(partDir, "${record.id}_muxed.$extAttempt")
                        val muxResult = MediaMuxerHelper.muxVideoAndAudio(videoPart, audioPart, candidateOut)
                        if (!muxResult.success || !candidateOut.exists()) {
                            throw IllegalStateException(
                                muxResult.errorReason ?: "Unable to mux video and audio into a playable file"
                            )
                        }
                        tempMergedFile = candidateOut
                        finalMime = muxResult.mimeType
                        finalExt = muxResult.extension
                    } else if (videoPart != null) {
                        val (mime, ext) = DownloadStorage.resolveMimeAndExtension(record.formatLabel, isAudioOnly = false)
                        if (!MediaMuxerHelper.verifyPlayableMediaFile(videoPart, expectVideo = true, expectAudio = false)) {
                            throw IllegalStateException("Downloaded video file failed playability verification")
                        }
                        tempMergedFile = videoPart
                        finalMime = mime
                        finalExt = ext
                    } else {
                        val (mime, ext) = DownloadStorage.resolveMimeAndExtension(record.formatLabel, isAudioOnly = true)
                        if (!MediaMuxerHelper.verifyPlayableMediaFile(audioPart!!, expectVideo = false, expectAudio = true)) {
                            throw IllegalStateException("Downloaded audio file failed playability verification")
                        }
                        tempMergedFile = audioPart
                        finalMime = mime
                        finalExt = ext
                    }

                    val published = DownloadStorage.publishToPublicStorage(
                        context = applicationContext,
                        tempFile = tempMergedFile,
                        title = record.title,
                        resolution = record.resolution,
                        isAudioOnly = record.isAudioOnly,
                        mimeType = finalMime,
                        extension = finalExt
                    ) ?: throw IllegalStateException("Failed to publish file to ${DownloadStorage.getPublicFolderDisplayLabel(record.isAudioOnly)}")

                    DownloadStorage.cleanupPartFiles(applicationContext, record.id)

                    dao.upsert(
                        record.copy(
                            videoFilePath = null,
                            audioFilePath = null,
                            outputFilePath = published.filePath,
                            publicContentUri = published.contentUri,
                            mimeType = finalMime,
                            isVerifiedPlayable = true,
                            downloadedBytes = published.sizeBytes,
                            totalBytes = published.sizeBytes,
                            speedBytesPerSec = 0L,
                            etaSeconds = 0L,
                            status = DownloadStatus.COMPLETED,
                            errorMessage = null,
                            completedAt = System.currentTimeMillis()
                        )
                    )
                    showCompletionNotification(record)
                    return@withContext Result.success()
                } catch (expired: ExpiredStreamUrlException) {
                    if (refreshedAlready) throw expired
                    refreshedAlready = true
                    val refreshed = refreshDownloadUrls(container, record)
                    if (!refreshed) throw expired
                    // Clear stale parts only if URL changed format? Range resume handles same stream, or retry cleanly:
                    DownloadStorage.cleanupPartFiles(applicationContext, record.id)
                }
            }
            Result.success()
        } catch (ce: CancellationException) {
            val latest = dao.getById(downloadId)
            if (latest != null && latest.status == DownloadStatus.DOWNLOADING) {
                dao.updateStatus(downloadId, DownloadStatus.PAUSED, null)
            }
            throw ce
        } catch (t: Throwable) {
            dao.updateStatus(
                downloadId,
                DownloadStatus.FAILED,
                t.message ?: "Download interrupted"
            )
            errorDao.insert(
                ErrorLogEntity(
                    tag = "DownloadWorker:${record.videoId}",
                    message = t.message ?: t.javaClass.simpleName,
                    details = t.stackTraceToString().take(1500)
                )
            )
            Result.failure()
        } finally {
            runCatching { container.downloadRepository.scheduleNextQueuedIfAvailable() }
        }
    }

    private suspend fun refreshDownloadUrls(
        container: com.aistudio.newtube.di.AppContainer,
        record: DownloadEntity
    ): Boolean {
        val details = container.youTubeRepository.extractStreamDetails(
            videoUrlOrId = record.videoWatchUrl.ifBlank { record.videoId },
            forceRefresh = true,
            fetchSponsorBlock = false,
            fetchDeArrow = false
        ).getOrNull() ?: return false

        val newAudio = if (record.isAudioOnly) {
            details.audioStreams.firstOrNull { MediaMuxerHelper.isMp4Audio(it) } ?: details.audioStreams.firstOrNull()
        } else null

        val targetHeight = record.resolution.filter { it.isDigit() }.toIntOrNull() ?: 720
        val newVideo = if (!record.isAudioOnly) {
            MediaMuxerHelper.selectBestDownloadableVideo(
                candidates = details.allPlayableResolutions,
                audioOptions = details.audioStreams,
                preferredHeight = targetHeight
            )
        } else null

        val pairedAudio = if (!record.isAudioOnly && newVideo?.isVideoOnly == true) {
            MediaMuxerHelper.selectCompatibleAudioForVideo(newVideo, details.audioStreams)
        } else newAudio

        val vUrl = if (record.isAudioOnly) null else newVideo?.url
        val aUrl = pairedAudio?.url
        if (vUrl.isNullOrBlank() && aUrl.isNullOrBlank()) return false

        container.database.downloadDao().updateStreamUrls(record.id, vUrl, aUrl)
        return true
    }

    private fun probeContentLength(client: OkHttpClient, url: String): Long {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", OkHttpDownloader.USER_AGENT)
                .header("Origin", "https://www.youtube.com")
                .header("Referer", "https://www.youtube.com/")
                .build()
            client.newCall(req).execute().use { resp ->
                resp.header("Content-Length")?.toLongOrNull() ?: 0L
            }
        }.getOrDefault(0L)
    }

    private suspend fun downloadFileWithResume(
        client: OkHttpClient,
        url: String,
        partFile: File,
        alreadyCompletedBytes: Long,
        combinedTotalBytes: Long,
        record: DownloadEntity,
        dao: DownloadDao
    ): Long {
        var attempt = 0
        while (true) {
            try {
                return downloadFileAttempt(
                    client = client,
                    url = url,
                    partFile = partFile,
                    alreadyCompletedBytes = alreadyCompletedBytes,
                    combinedTotalBytes = combinedTotalBytes,
                    record = record,
                    dao = dao
                )
            } catch (expired: ExpiredStreamUrlException) {
                throw expired
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                attempt++
                if (attempt >= 3) throw t
                delay(attempt * 1500L)
            }
        }
    }

    private suspend fun downloadFileAttempt(
        client: OkHttpClient,
        url: String,
        partFile: File,
        alreadyCompletedBytes: Long,
        combinedTotalBytes: Long,
        record: DownloadEntity,
        dao: DownloadDao
    ): Long {
        val existingBytes = if (partFile.exists()) partFile.length() else 0L
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", OkHttpDownloader.USER_AGENT)
            .header("Origin", "https://www.youtube.com")
            .header("Referer", "https://www.youtube.com/")
        if (existingBytes > 0L) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }

        val response = client.newCall(reqBuilder.build()).execute()
        response.use { resp ->
            if (resp.code == 403 || resp.code == 410) {
                throw ExpiredStreamUrlException(resp.code)
            }
            if (resp.code == 416 && existingBytes > 0L) {
                return existingBytes
            }
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}: ${resp.message}")
            }

            val appendMode = resp.code == 206 && existingBytes > 0L
            val body = resp.body ?: throw IllegalStateException("Empty download response")
            val responseLength = body.contentLength().coerceAtLeast(0L)
            val fileTotal = if (appendMode) existingBytes + responseLength else responseLength
            val effectiveTotal = if (combinedTotalBytes > 0L) combinedTotalBytes else (alreadyCompletedBytes + fileTotal)

            var currentFileBytes = if (appendMode) existingBytes else 0L
            val buffer = ByteArray(32 * 1024)
            var lastReportTime = System.currentTimeMillis()
            var bytesSinceLastReport = 0L

            body.byteStream().use { input ->
                FileOutputStream(partFile, appendMode).use { output ->
                    while (true) {
                        if (isStopped) throw CancellationException("WorkManager stopped download")
                        val latestStatus = dao.getById(record.id)?.status
                        if (latestStatus == DownloadStatus.PAUSED || latestStatus == DownloadStatus.CANCELLED) {
                            throw CancellationException("User paused or cancelled")
                        }

                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        currentFileBytes += read
                        bytesSinceLastReport += read

                        val now = System.currentTimeMillis()
                        val elapsedMs = now - lastReportTime
                        if (elapsedMs >= 500L) {
                            val speed = (bytesSinceLastReport * 1000L) / elapsedMs.coerceAtLeast(1L)
                            val totalDone = alreadyCompletedBytes + currentFileBytes
                            val remaining = (effectiveTotal - totalDone).coerceAtLeast(0L)
                            val eta = if (speed > 0L && effectiveTotal > 0L) remaining / speed else -1L
                            dao.updateProgress(
                                id = record.id,
                                downloadedBytes = totalDone,
                                totalBytes = effectiveTotal,
                                speed = speed,
                                eta = eta,
                                status = DownloadStatus.DOWNLOADING
                            )
                            val pct = if (effectiveTotal > 0L) ((totalDone * 100) / effectiveTotal).toInt() else 0
                            runCatching { setForeground(createForegroundInfo(record.title, pct)) }
                            lastReportTime = now
                            bytesSinceLastReport = 0L
                        }
                    }
                    output.flush()
                }
            }
            return currentFileBytes
        }
    }

    private fun showCompletionNotification(record: DownloadEntity) {
        val nm = applicationContext.getSystemService(NotificationManager::class.java) ?: return
        val tapIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            applicationContext,
            record.id.hashCode(),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val folder = DownloadStorage.getPublicFolderDisplayLabel(record.isAudioOnly)
        val notif = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(applicationContext.getString(R.string.download_completed_notif, record.title))
            .setContentText("Saved to $folder")
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching { nm.notify(record.id.hashCode(), notif) }
    }

    private fun createForegroundInfo(title: String, progressPercent: Int): ForegroundInfo {
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(applicationContext.getString(R.string.download_in_progress, title))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progressPercent.coerceIn(0, 100), progressPercent <= 0)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = applicationContext.getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                applicationContext.getString(R.string.download_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        const val KEY_DOWNLOAD_ID = "download_id"
        private const val CHANNEL_ID = "newtube_downloads_channel"
        private const val NOTIFICATION_ID = 4021
    }
}
