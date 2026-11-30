package top.boluofan.musictv.ui.mv

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import top.boluofan.musictv.data.api.ApiClient
import top.boluofan.musictv.data.model.DiscoverMv
import javax.inject.Inject

data class MvCenterUiState(
    val source: String = "all",
    val area: String = "",
    val channel: String = "first",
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

    init { loadFirstPage() }

    fun selectSource(source: String) {
        val old = _uiState.value
        if (old.source == source) return
        _uiState.value = old.copy(
            source = source,
            area = if (source == "wy" || source == "tx" || source == "all") old.area else "",
            channel = if (source == "wy" || source == "all") old.channel else "first",
            page = 1,
            mvs = emptyList(),
            error = null
        )
        loadFirstPage()
    }

    fun selectArea(area: String) {
        if (_uiState.value.area == area) return
        _uiState.value = _uiState.value.copy(area = area, page = 1, mvs = emptyList(), error = null)
        loadFirstPage()
    }

    fun selectChannel(channel: String) {
        if (_uiState.value.channel == channel) return
        _uiState.value = _uiState.value.copy(channel = channel, page = 1, mvs = emptyList(), error = null)
        loadFirstPage()
    }

    fun refresh() = loadFirstPage()

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || state.mvs.isEmpty() || !state.hasMore) return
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

    private fun loadFirstPage() {
        val state = _uiState.value
        val id = ++requestId
        _uiState.value = state.copy(isLoading = true, isLoadingMore = false, page = 1, hasMore = true, mvs = emptyList(), error = null)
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
                    if (id == requestId) _uiState.value = _uiState.value.copy(
                        mvs = items.distinctBy { "${it.source}:${it.id}" },
                        page = 1,
                        hasMore = items.size >= 12,
                        isLoading = false,
                        error = null
                    )
                },
                onFailure = { error ->
                    if (id == requestId) _uiState.value = _uiState.value.copy(isLoading = false, error = error.message ?: "MV 专区加载失败")
                }
            )
        }
    }
}
