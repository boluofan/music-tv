package top.boluofan.musictv.ui.mv

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import top.boluofan.musictv.data.api.ApiClient
import top.boluofan.musictv.data.model.DiscoverMv
import javax.inject.Inject

enum class MvSearchMode(val label: String) {
    SONG("歌名"),
    ARTIST("歌手")
}

data class MvCenterUiState(
    val source: String = "all",
    val area: String = "",
    val channel: String = "first",
    val query: String = "",
    val tips: List<String> = emptyList(),
    val searchMode: MvSearchMode = MvSearchMode.SONG,
    val isSearchResult: Boolean = false,
    val page: Int = 1,
    val hasMore: Boolean = true,
    val mvs: List<DiscoverMv> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null
) {
    val supportsArea: Boolean get() = source == "wy" || source == "tx"
    val supportsChannel: Boolean get() = source == "wy"
}

@HiltViewModel
class MvCenterViewModel @Inject constructor() : ViewModel() {
    private val _uiState = MutableStateFlow(MvCenterUiState())
    val uiState: StateFlow<MvCenterUiState> = _uiState.asStateFlow()
    private var requestId = 0
    private var tipJob: Job? = null

    init { loadFirstPage() }

    fun onQueryChanged(value: String) {
        val current = _uiState.value
        _uiState.value = current.copy(query = value, tips = if (value.isBlank()) emptyList() else current.tips)
        tipJob?.cancel()
        val keyword = value.trim()
        if (keyword.isNotEmpty()) {
            val source = current.source
            tipJob = viewModelScope.launch {
                delay(300)
                runCatching { ApiClient.getMusicApi().getTipSearch(keyword, source) }
                    .onSuccess { result ->
                        val latest = _uiState.value
                        if (latest.query.trim() == keyword && latest.source == source) {
                            _uiState.value = latest.copy(tips = result.orEmpty())
                        }
                    }
            }
        } else {
            _uiState.value = _uiState.value.copy(tips = emptyList())
        }
    }

    fun selectSearchMode(mode: MvSearchMode) {
        if (_uiState.value.searchMode == mode) return
        _uiState.value = _uiState.value.copy(searchMode = mode)
        if (_uiState.value.query.isNotBlank()) search()
    }

    fun selectSource(source: String) {
        val old = _uiState.value
        if (old.source == source) return
        tipJob?.cancel()
        _uiState.value = old.copy(
            source = source,
            tips = emptyList(),
            area = if (source == "wy" || source == "tx" || source == "all") old.area else "",
            channel = if (source == "wy" || source == "all") old.channel else "first",
            isSearchResult = false,
            page = 1,
            mvs = emptyList(),
            error = null
        )
        loadFirstPage()
    }

    fun selectArea(area: String) {
        if (_uiState.value.area == area) return
        _uiState.value = _uiState.value.copy(area = area, isSearchResult = false, page = 1, mvs = emptyList(), error = null)
        loadFirstPage()
    }

    fun selectChannel(channel: String) {
        if (_uiState.value.channel == channel) return
        _uiState.value = _uiState.value.copy(channel = channel, isSearchResult = false, page = 1, mvs = emptyList(), error = null)
        loadFirstPage()
    }

    fun refresh() {
        if (_uiState.value.isSearchResult) search() else loadFirstPage()
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || state.mvs.isEmpty() || state.isSearchResult) return
        val nextPage = state.page + 1
        val id = ++requestId
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoadingMore = true)
            runCatching {
                ApiClient.getMusicApi().getDiscoverMvs(
                    kind = "mvs",
                    source = state.source,
                    area = state.area,
                    type = state.channel,
                    page = nextPage
                ).list.orEmpty()
            }.fold(
                onSuccess = { items ->
                    if (id != requestId) return@fold
                    val current = _uiState.value
                    _uiState.value = current.copy(
                        mvs = (current.mvs + items).distinctBy { "${it.source}:${it.id}" },
                        page = nextPage,
                        hasMore = items.size >= 12,
                        isLoadingMore = false,
                        error = null
                    )
                },
                onFailure = { error ->
                    if (id == requestId) _uiState.value = _uiState.value.copy(isLoadingMore = false, error = error.message)
                }
            )
        }
    }

    fun search() {
        val state = _uiState.value
        val query = state.query.trim()
        if (query.isBlank()) {
            _uiState.value = state.copy(isSearchResult = false, page = 1, mvs = emptyList())
            loadFirstPage()
            return
        }
        val id = ++requestId
        _uiState.value = state.copy(isLoading = true, isLoadingMore = false, isSearchResult = true, mvs = emptyList(), error = null, page = 1)
        viewModelScope.launch {
            runCatching {
                val sources = if (state.source == "all") listOf("wy", "tx", "kw") else listOf(state.source)
                val results = coroutineScope {
                    sources.map { source ->
                        async {
                            when (state.searchMode) {
                                MvSearchMode.SONG -> {
                                    ApiClient.getMusicApi().getSongMvs(source = source, name = query).list.orEmpty()
                                        .map { mv ->
                                            DiscoverMv(
                                                id = mv.id,
                                                name = mv.name,
                                                artist = mv.artist,
                                                img = mv.cover,
                                                duration = mv.duration,
                                                source = mv.source
                                            )
                                        }
                                }
                                MvSearchMode.ARTIST -> searchArtistMvs(source, query)
                            }
                        }
                    }.awaitAll().flatten().distinctBy { "${it.source}:${it.id}" }
                }
                results
            }.fold(
                onSuccess = { items ->
                    if (id == requestId) _uiState.value = _uiState.value.copy(mvs = items, isLoading = false, error = null)
                },
                onFailure = { error ->
                    if (id == requestId) _uiState.value = _uiState.value.copy(isLoading = false, error = error.message ?: "MV 搜索失败")
                }
            )
        }
    }

    private suspend fun searchArtistMvs(source: String, keyword: String): List<DiscoverMv> = coroutineScope {
        val artists = ApiClient.getMusicApi().searchSingers(keyword, source, page = 1, limit = 6).items
        artists.take(2).map { artist ->
            async {
                val artistId = artist.id ?: return@async emptyList()
                val songs = ApiClient.getMusicApi().getArtistSongs(source, artistId).take(3)
                songs.map { song ->
                    async {
                        ApiClient.getMusicApi().getSongMvs(
                            source = source,
                            songmid = song.songId,
                            name = song.name.orEmpty(),
                            singer = artist.name.orEmpty()
                        ).list.orEmpty().map { mv ->
                            DiscoverMv(
                                id = mv.id,
                                name = mv.name,
                                artist = mv.artist ?: artist.name,
                                img = mv.cover,
                                duration = mv.duration,
                                source = mv.source
                            )
                        }
                    }
                }.awaitAll().flatten()
            }
        }.awaitAll().flatten().distinctBy { "${it.source}:${it.id}" }
    }

    private fun loadFirstPage() {
        val state = _uiState.value
        val id = ++requestId
        _uiState.value = state.copy(isLoading = true, isLoadingMore = false, isSearchResult = false, page = 1, hasMore = true, mvs = emptyList(), error = null)
        viewModelScope.launch {
            runCatching {
                ApiClient.getMusicApi().getDiscoverMvs(
                    kind = "mvs",
                    source = state.source,
                    area = state.area,
                    type = state.channel,
                    page = 1
                ).list.orEmpty()
            }.fold(
                onSuccess = { items ->
                    if (id == requestId) _uiState.value = _uiState.value.copy(mvs = items.distinctBy { "${it.source}:${it.id}" }, page = 1, hasMore = items.size >= 12, isLoading = false, error = null)
                },
                onFailure = { error ->
                    if (id == requestId) _uiState.value = _uiState.value.copy(isLoading = false, error = error.message ?: "MV 专区加载失败")
                }
            )
        }
    }
}
