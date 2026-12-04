package top.boluofan.musictv.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import top.boluofan.musictv.data.api.ApiClient
import top.boluofan.musictv.data.api.QqSingerApi
import top.boluofan.musictv.data.api.SearchEnvelope
import top.boluofan.musictv.data.model.AlbumItem
import top.boluofan.musictv.data.model.MusicInfo
import top.boluofan.musictv.data.model.Playlist
import top.boluofan.musictv.data.model.SearchArtistItem
import top.boluofan.musictv.ui.config.ConfigWebServer
import javax.inject.Inject

enum class SearchType(val label: String, val apiType: String) {
    SONG("歌曲", "song"),
    SINGER("歌手", "singer"),
    ALBUM("专辑", "album"),
    PLAYLIST("歌单", "playlist")
}

private val SOURCE_SUPPORTED_TYPES: Map<String, List<SearchType>> = mapOf(
    "kw" to listOf(SearchType.SONG, SearchType.PLAYLIST),
    "kg" to listOf(SearchType.SONG, SearchType.PLAYLIST),
    "tx" to listOf(SearchType.SONG, SearchType.SINGER, SearchType.ALBUM, SearchType.PLAYLIST),
    "wy" to listOf(SearchType.SONG, SearchType.SINGER, SearchType.ALBUM, SearchType.PLAYLIST),
    "mg" to listOf(SearchType.SONG, SearchType.PLAYLIST)
)

fun supportedTypesForSource(source: String): List<SearchType> =
    SOURCE_SUPPORTED_TYPES[source] ?: listOf(SearchType.SONG)

fun supportedSourcesForType(type: SearchType): List<String> =
    SOURCE_SUPPORTED_TYPES.filter { type in it.value }.keys.toList()

data class SearchPage<T>(
    val items: List<T> = emptyList(),
    val page: Int = 1,
    val total: Int? = null,
    val hasMore: Boolean = false
) {
    fun append(
        page: Int,
        incoming: List<T>,
        total: Int?,
        hasMore: Boolean,
        key: (T) -> Any?
    ): SearchPage<T> {
        val merged = (items + incoming).distinctBy(key)
        return SearchPage(
            items = merged,
            page = page,
            total = total ?: this.total,
            hasMore = hasMore && merged.size > items.size
        )
    }
}

data class SearchUiState(
    val query: String = "",
    val type: SearchType = SearchType.SONG,
    val source: String = "tx",
    val hotTags: List<String> = emptyList(),
    val tips: List<String> = emptyList(),
    val songResults: SearchPage<MusicInfo> = SearchPage(),
    val singerResults: SearchPage<SearchArtistItem> = SearchPage(),
    val albumResults: SearchPage<AlbumItem> = SearchPage(),
    val playlistResults: SearchPage<Playlist> = SearchPage(),
    val isSearching: Boolean = false,
    val isLoadingMore: Boolean = false,
    val loadMoreError: String? = null,
    val hasSearched: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class SearchViewModel @Inject constructor() : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var loadMoreJob: Job? = null
    private var loadMoreGeneration = 0
    private var tipJob: Job? = null
    private var hotTagsJob: Job? = null

    /** QQ 热门歌手与当前音乐源无关，切页签时不必重复请求第三方 */
    private var singerHotCache: List<String>? = null

    init {
        loadHotTags()
    }

    /**
     * 热门推荐词：
     * - 「歌手」页用 QQ 音乐热门歌手（参考 PR #21），失败时回退到 lxserver 热搜；
     * - 其它页仍用 lxserver 各音源的官方热搜。
     */
    fun loadHotTags() {
        val requestType = _uiState.value.type
        val requestSource = _uiState.value.source
        hotTagsJob?.cancel()
        hotTagsJob = viewModelScope.launch {
            if (requestType == SearchType.SINGER) {
                val singers = singerHotCache
                    ?: runCatching { QqSingerApi.hotSingers() }
                        .getOrNull()?.takeIf { it.isNotEmpty() }
                        ?.also { singerHotCache = it }
                if (singers != null) {
                    applyHotTags(requestType, requestSource, singers)
                    return@launch
                }
            }
            runCatching { ApiClient.getMusicApi().getHotSearch(requestSource) }
                .onSuccess { resp -> applyHotTags(requestType, requestSource, resp.list.orEmpty()) }
        }
    }

    // 请求返回时若用户已切换类型/平台，丢弃过期结果
    private fun applyHotTags(type: SearchType, source: String, tags: List<String>) {
        val state = _uiState.value
        if (state.type == type && state.source == source) {
            _uiState.value = state.copy(hotTags = tags)
        }
    }

    fun selectSource(source: String) {
        if (_uiState.value.source == source) return
        val supported = supportedTypesForSource(source)
        val type = if (_uiState.value.type in supported) _uiState.value.type else supported.first()
        _uiState.value = _uiState.value.copy(source = source, type = type)
        loadHotTags()
        if (_uiState.value.query.isNotBlank()) search()
    }

    fun selectType(type: SearchType) {
        if (_uiState.value.type == type) return
        val supported = supportedSourcesForType(type)
        val source = if (_uiState.value.source in supported) _uiState.value.source
        else supported.firstOrNull() ?: _uiState.value.source
        val oldType = _uiState.value.type
        // 进入/离开「歌手」时推荐词数据源不同，先清空避免短暂显示上一次的内容
        val clearHotTags = type == SearchType.SINGER || oldType == SearchType.SINGER
        _uiState.value = _uiState.value.copy(
            type = type, source = source, hasSearched = false,
            hotTags = if (clearHotTags) emptyList() else _uiState.value.hotTags
        )
        if (clearHotTags) loadHotTags()
        if (_uiState.value.query.isNotBlank()) search()
    }

    fun onQueryChanged(query: String) {
        val state = _uiState.value
        val trimmed = query.trim()
        _uiState.value = state.copy(
            query = query,
            tips = if (trimmed.length >= 1) state.tips else emptyList()
        )
        // 输入防抖拉提示词
        tipJob?.cancel()
        if (trimmed.length >= 1) {
            tipJob = viewModelScope.launch {
                delay(300)
                runCatching {
                    ApiClient.getMusicApi().getTipSearch(trimmed, state.source)
                }.onSuccess { tips ->
                    _uiState.value = _uiState.value.copy(tips = tips.orEmpty())
                }
            }
        }
    }

    fun search() {
        val state = _uiState.value
        val keyword = state.query.trim()
        if (keyword.isBlank()) return
        searchJob?.cancel()
        loadMoreJob?.cancel()
        loadMoreGeneration++
        _uiState.value = state.copy(
            isSearching = true,
            isLoadingMore = false,
            loadMoreError = null,
            hasSearched = true,
            error = null
        )
        searchJob = viewModelScope.launch {
            try {
                val outcome = performSearch(state, keyword, page = 1)
                if (!isCurrentSearch(state, keyword)) {
                    _uiState.update { it.copy(isSearching = false) }
                    return@launch
                }
                _uiState.update {
                    it.applyFirstPage(state.type, outcome).copy(isSearching = false, error = null)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isCurrentSearch(state, keyword)) {
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            error = friendlySearchError(e, state.type, state.source)
                        )
                    }
                }
            }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        val keyword = state.query.trim()
        val currentPage = state.currentPage()
        if (keyword.isBlank() || state.isSearching || state.isLoadingMore || !currentPage.hasMore) return
        if (loadMoreJob?.isActive == true) return
        val generation = ++loadMoreGeneration
        loadMoreJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true, loadMoreError = null) }
            try {
                val nextPage = currentPage.page + 1
                val outcome = performSearch(state, keyword, nextPage)
                if (!isCurrentSearch(state, keyword)) return@launch
                _uiState.update {
                    it.appendPage(state.type, outcome, nextPage).copy(isLoadingMore = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isCurrentSearch(state, keyword)) {
                    _uiState.update {
                        it.copy(
                            isLoadingMore = false,
                            loadMoreError = friendlySearchError(e, state.type, state.source)
                        )
                    }
                }
            } finally {
                if (loadMoreGeneration == generation) {
                    _uiState.update { it.copy(isLoadingMore = false) }
                }
            }
        }
    }

    private suspend fun performSearch(state: SearchUiState, keyword: String, page: Int): SearchOutcome {
        val api = ApiClient.getMusicApi()
        return when (state.type) {
            SearchType.SONG -> {
                val envelope = api.search(
                    name = keyword, source = state.source, page = page, limit = SONG_PAGE_SIZE,
                    type = "song", pages = 1
                )
                SearchOutcome(
                    songs = envelope.items.take(SONG_PAGE_SIZE),
                    total = envelope.total,
                    hasMore = envelope.hasNextPage(page, SONG_PAGE_SIZE)
                )
            }
            SearchType.SINGER -> {
                val envelope = api.searchSingers(
                    name = keyword, source = state.source, page = page, limit = ARTIST_PAGE_SIZE
                )
                SearchOutcome(
                    singers = envelope.items,
                    total = envelope.total,
                    hasMore = envelope.hasNextPage(page, ARTIST_PAGE_SIZE)
                )
            }
            SearchType.ALBUM -> {
                val envelope = api.searchAlbums(
                    name = keyword, source = state.source, page = page, limit = ALBUM_PAGE_SIZE
                )
                SearchOutcome(
                    albums = envelope.items,
                    total = envelope.total,
                    hasMore = envelope.hasNextPage(page, ALBUM_PAGE_SIZE)
                )
            }
            SearchType.PLAYLIST -> {
                val response = api.searchSongList(
                    source = state.source, text = keyword, page = page
                )
                val items = response.list.orEmpty()
                val limit = response.limit.takeIf { it > 0 } ?: PLAYLIST_PAGE_SIZE
                val total = response.total.takeIf { it > 0 }
                SearchOutcome(
                    playlists = items,
                    total = total,
                    hasMore = if (total != null) page * limit < total else items.size >= limit
                )
            }
        }
    }

    private fun SearchEnvelope<*>.hasNextPage(page: Int, fallbackLimit: Int): Boolean {
        hasMore?.let { return it }
        if (!isEnvelopeResponse) return items.isNotEmpty()
        val serverPageSize = pageSize?.takeIf { it > 0 } ?: fallbackLimit
        total?.let { return page * serverPageSize < it }
        allPage?.let { return page < it }
        return items.size >= serverPageSize
    }

    private fun isCurrentSearch(state: SearchUiState, keyword: String): Boolean {
        val current = _uiState.value
        return current.query.trim() == keyword &&
            current.type == state.type &&
            current.source == state.source
    }

    private fun SearchUiState.currentPage(): SearchPage<*> = when (type) {
        SearchType.SONG -> songResults
        SearchType.SINGER -> singerResults
        SearchType.ALBUM -> albumResults
        SearchType.PLAYLIST -> playlistResults
    }

    private fun SearchUiState.applyFirstPage(type: SearchType, outcome: SearchOutcome): SearchUiState =
        when (type) {
            SearchType.SONG -> copy(
                songResults = SearchPage(
                    items = outcome.songs.distinctBy { it.source to it.songId },
                    page = 1,
                    total = outcome.total,
                    hasMore = outcome.hasMore && outcome.songs.isNotEmpty()
                )
            )
            SearchType.SINGER -> copy(
                singerResults = SearchPage(
                    items = outcome.singers.distinctBy { it.id ?: it.name },
                    page = 1,
                    total = outcome.total,
                    hasMore = outcome.hasMore && outcome.singers.isNotEmpty()
                )
            )
            SearchType.ALBUM -> copy(
                albumResults = SearchPage(
                    items = outcome.albums.distinctBy { it.id ?: it.name },
                    page = 1,
                    total = outcome.total,
                    hasMore = outcome.hasMore && outcome.albums.isNotEmpty()
                )
            )
            SearchType.PLAYLIST -> copy(
                playlistResults = SearchPage(
                    items = outcome.playlists.distinctBy { it.id ?: it.name },
                    page = 1,
                    total = outcome.total,
                    hasMore = outcome.hasMore && outcome.playlists.isNotEmpty()
                )
            )
        }

    private fun SearchUiState.appendPage(
        type: SearchType,
        outcome: SearchOutcome,
        page: Int
    ): SearchUiState = when (type) {
        SearchType.SONG -> copy(
            songResults = songResults.append(
                page, outcome.songs, outcome.total, outcome.hasMore
            ) { it.source to it.songId }
        )
        SearchType.SINGER -> copy(
            singerResults = singerResults.append(
                page, outcome.singers, outcome.total, outcome.hasMore
            ) { it.id ?: it.name }
        )
        SearchType.ALBUM -> copy(
            albumResults = albumResults.append(
                page, outcome.albums, outcome.total, outcome.hasMore
            ) { it.id ?: it.name }
        )
        SearchType.PLAYLIST -> copy(
            playlistResults = playlistResults.append(
                page, outcome.playlists, outcome.total, outcome.hasMore
            ) { it.id ?: it.name }
        )
    }

    private data class SearchOutcome(
        val songs: List<MusicInfo> = emptyList(),
        val singers: List<SearchArtistItem> = emptyList(),
        val albums: List<AlbumItem> = emptyList(),
        val playlists: List<Playlist> = emptyList(),
        val total: Int? = null,
        val hasMore: Boolean = false
    )

    fun clearSearch() {
        searchJob?.cancel()
        loadMoreJob?.cancel()
        loadMoreGeneration++
        tipJob?.cancel()
        _uiState.value = _uiState.value.copy(
            query = "", tips = emptyList(), isSearching = false, isLoadingMore = false,
            loadMoreError = null, hasSearched = false, error = null,
            songResults = SearchPage(), singerResults = SearchPage(),
            albumResults = SearchPage(), playlistResults = SearchPage()
        )
    }

    private var remoteServer: SearchWebServer? = null

    private val _remoteUrl = MutableStateFlow<String?>(null)
    val remoteUrl: StateFlow<String?> = _remoteUrl.asStateFlow()

    private val _remoteSubmitEvents = MutableSharedFlow<Unit>()
    val remoteSubmitEvents: SharedFlow<Unit> = _remoteSubmitEvents.asSharedFlow()

    fun startRemoteInput() {
        if (remoteServer != null) return
        val ip = ConfigWebServer.localIpAddress() ?: return
        for (port in REMOTE_PORTS) {
            val server = SearchWebServer(port) { keyword ->
                viewModelScope.launch {
                    onQueryChanged(keyword)
                    search()
                    _remoteSubmitEvents.emit(Unit)
                }
            }
            if (runCatching { server.start() }.isSuccess) {
                remoteServer = server
                _remoteUrl.value = "http://$ip:$port"
                return
            }
        }
    }

    fun stopRemoteInput() {
        remoteServer?.stop()
        remoteServer = null
        _remoteUrl.value = null
    }

    override fun onCleared() {
        stopRemoteInput()
    }

    private fun friendlySearchError(e: Throwable, type: SearchType, source: String): String {
        val serverMsg = (e as? retrofit2.HttpException)?.response()?.errorBody()?.string()
        if (serverMsg != null && serverMsg.contains("does not support")) {
            return "音乐源 $source 不支持${type.label}搜索，请切换音乐源（如 tx/wy）"
        }
        return when (type) {
            SearchType.PLAYLIST -> "歌单搜索失败：${e.message ?: "未知错误"}"
            else -> e.message ?: "搜索失败"
        }
    }

    companion object {
        private val REMOTE_PORTS = intArrayOf(18903, 18904, 18905, 18906)
        private const val SONG_PAGE_SIZE = 60
        private const val ARTIST_PAGE_SIZE = 30
        private const val ALBUM_PAGE_SIZE = 30
        private const val PLAYLIST_PAGE_SIZE = 30
    }
}
