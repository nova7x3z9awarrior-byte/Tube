package com.aistudio.newtube.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.aistudio.newtube.data.local.WatchHistoryEntity
import com.aistudio.newtube.di.AppContainer
import com.aistudio.newtube.domain.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class HomeCategory(val label: String, val query: String?) {
    HOME("Home", null),
    MUSIC("Music", "new music videos full"),
    GAMING("Gaming", "gaming walkthrough review"),
    TECH("Tech", "technology engineering review"),
    EDUCATION("Education", "science documentary explained"),
    PODCASTS("Podcasts", "video podcast interview full")
}

data class HomeUiState(
    val selectedCategory: HomeCategory = HomeCategory.HOME,
    val videos: List<VideoItem> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
    val isGridLayout: Boolean = false,
    val isPersonalizedSignedInFeed: Boolean = false
)

class HomeViewModel(private val container: AppContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    val continueWatching: StateFlow<List<VideoItem>> = container.database.watchHistoryDao()
        .observeContinueWatching()
        .map { list -> list.filterNot { it.isShorts }.map { it.toVideoItem() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        loadCategory(HomeCategory.HOME)
        viewModelScope.launch {
            var lastAccountId = container.accountManager.activeAccount.value?.accountId
            container.accountManager.activeAccount.collect { account ->
                val currentId = account?.accountId
                if (currentId != lastAccountId) {
                    lastAccountId = currentId
                    if (_uiState.value.selectedCategory == HomeCategory.HOME) {
                        loadCategory(HomeCategory.HOME, forceRefresh = true)
                    }
                }
            }
        }
    }

    fun selectCategory(category: HomeCategory) {
        if (_uiState.value.selectedCategory == category && _uiState.value.videos.isNotEmpty()) return
        loadCategory(category, forceRefresh = false)
    }

    fun refresh() {
        loadCategory(_uiState.value.selectedCategory, forceRefresh = true)
    }

    fun toggleLayoutMode() {
        _uiState.update { it.copy(isGridLayout = !it.isGridLayout) }
    }

    private fun loadCategory(category: HomeCategory, forceRefresh: Boolean = false) {
        _uiState.update { it.copy(selectedCategory = category, isLoading = true, error = null) }
        viewModelScope.launch {
            var personalized = false
            val result = if (category.query == null) {
                val signedInHome = runCatching {
                    if (container.accountManager.isSignedIn()) {
                        val videos = container.accountManager.fetchSignedInHomeFeed()
                        if (videos.isNotEmpty()) {
                            personalized = true
                            videos
                        } else null
                    } else null
                }.getOrNull()

                if (signedInHome != null) {
                    Result.success(signedInHome)
                } else {
                    val (historyUrls, subs) = withContext(Dispatchers.IO) {
                        val history = container.database.watchHistoryDao().observeAll().first()
                            .filterNot { it.isShorts }
                            .take(4)
                            .map { it.url }
                        val subscriptions = container.database.subscriptionDao().getAllSync()
                        history to subscriptions
                    }
                    container.youTubeRepository.fetchHomeRecommendations(
                        recentWatchUrls = historyUrls,
                        subscriptions = subs,
                        forceRefresh = forceRefresh
                    )
                }
            } else {
                container.youTubeRepository.fetchCategoryFeed(category.query, forceRefresh)
            }

            _uiState.update { state ->
                if (result.isSuccess) {
                    state.copy(
                        videos = result.getOrThrow().filterNot { it.isShorts || it.url.contains("/shorts/") },
                        isLoading = false,
                        error = null,
                        isPersonalizedSignedInFeed = personalized
                    )
                } else {
                    state.copy(
                        isLoading = false,
                        error = result.exceptionOrNull()?.message ?: "Unable to load Home feed. Check connection."
                    )
                }
            }
        }
    }

    companion object {
        fun factory(container: AppContainer) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = HomeViewModel(container) as T
        }
    }
}

fun WatchHistoryEntity.toVideoItem(): VideoItem = VideoItem(
    videoId = videoId,
    url = url,
    title = title,
    channelName = channelName,
    channelId = channelId,
    channelUrl = channelUrl,
    channelAvatarUrl = channelAvatarUrl,
    thumbnailUrl = thumbnailUrl,
    durationSeconds = durationSeconds,
    viewCount = viewCount,
    uploadDateText = uploadDateText,
    watchedPositionMs = watchedPositionMs,
    totalDurationMs = totalDurationMs,
    isLiked = isLiked,
    isShorts = isShorts
)
