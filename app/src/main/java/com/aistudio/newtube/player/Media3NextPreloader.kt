package com.aistudio.newtube.player

import com.aistudio.newtube.data.extractor.YouTubeRepository
import com.aistudio.newtube.domain.model.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Pre-extracts stream metadata for the upcoming queued or related video
 * once the current video passes 65% completion so transitions start quickly.
 */
class Media3NextPreloader(
    private val repository: YouTubeRepository,
    private val scope: CoroutineScope
) {
    private var lastPreloadedVideoId: String? = null
    private var preloadJob: Job? = null

    fun maybePreloadNext(
        queue: List<VideoItem>,
        currentIndex: Int,
        relatedFallback: List<VideoItem>,
        progressFraction: Float
    ) {
        if (progressFraction < 0.65f) return

        val candidate = queue.getOrNull(currentIndex + 1) ?: relatedFallback.firstOrNull() ?: return
        if (candidate.videoId.isBlank() || candidate.videoId == lastPreloadedVideoId) return

        lastPreloadedVideoId = candidate.videoId
        preloadJob?.cancel()
        preloadJob = scope.launch {
            runCatching {
                repository.extractStreamDetails(
                    videoUrlOrId = candidate.url.ifBlank { candidate.videoId },
                    forceRefresh = false,
                    fetchSponsorBlock = false,
                    fetchDeArrow = false
                )
            }
        }
    }

    fun reset() {
        preloadJob?.cancel()
        preloadJob = null
        lastPreloadedVideoId = null
    }
}
