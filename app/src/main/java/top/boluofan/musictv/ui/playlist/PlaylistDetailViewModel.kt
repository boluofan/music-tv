package top.boluofan.musictv.ui.playlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import top.boluofan.musictv.data.api.ApiClient
import top.boluofan.musictv.data.model.AllSongsPlaylist
import top.boluofan.musictv.data.model.ListData
import top.boluofan.musictv.data.model.MusicInfo
import top.boluofan.musictv.data.model.Playlist
import top.boluofan.musictv.data.repository.AllSongsCache
import top.boluofan.musictv.data.repository.PlaylistCoverRepository
import top.boluofan.musictv.data.repository.UserRepository
import javax.inject.Inject

data class PlaylistDetailUiState(
    val playlist: Playlist? = null,
    val songs: List<MusicInfo> = emptyList(),
    val isLoading: Boolean = true,
    val isUserList: Boolean = false,
    val isVirtual: Boolean = false,
    val error: String? = null,
    val isPlayingListAdded: Boolean = false,
    val addToUserListLoading: Boolean = false
)

@HiltViewModel
class PlaylistDetailViewModel @Inject constructor(
    private val userRepository: UserRepository,
    private val playlistCoverRepository: PlaylistCoverRepository,
    private val allSongsCache: AllSongsCache
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlaylistDetailUiState())
    val uiState: StateFlow<PlaylistDetailUiState> = _uiState.asStateFlow()

    /** 与应用级封面缓存共享，保证首页与详情页看到同一组拼贴封面 */
    val playlistCovers: StateFlow<Map<String, List<String>>> = playlistCoverRepository.covers

    fun ensurePlaylistCovers(playlist: Playlist) = playlistCoverRepository.ensureLoaded(playlist)

    private var loadJob: Job? = null

    /**
     * 加载歌单详情：
     * - [source] 为 null：我的歌单（default/love/userList），歌曲内嵌在 /api/user/list 响应中
     * - [source] 非 null：歌单广场歌单，走 songList/detail
     */
    fun load(playlistId: String, source: String?) {
        loadJob?.cancel()
        _uiState.value = PlaylistDetailUiState(isLoading = true)
        loadJob = viewModelScope.launch {
            if (AllSongsPlaylist.isAllSongs(playlistId)) {
                loadVirtual()
            } else if (source == null) {
                loadFromUserList(playlistId)
            } else {
                loadFromServer(source, playlistId)
            }
        }
    }

    /** 全部曲库虚拟歌单：跟随缓存进度展示已载入歌曲，不等全量即可播放 */
    private suspend fun loadVirtual() {
        allSongsCache.ensureLoading()
        allSongsCache.state.collect { cache ->
            val playlist = AllSongsPlaylist.playlist(cache.songs)
            _uiState.value = _uiState.value.copy(
                playlist = playlist,
                songs = cache.songs,
                isVirtual = true,
                isLoading = cache.isLoading && cache.songs.isEmpty(),
                error = cache.error
            )
        }
    }

    private suspend fun loadFromUserList(playlistId: String) {
        runCatching { userRepository.getUserList() }.fold(
            onSuccess = { list -> resolveFromListData(list, playlistId) },
            onFailure = { e ->
                _uiState.value = _uiState.value.copy(isLoading = false, error = e.message)
            }
        )
    }

    private fun resolveFromListData(list: ListData, playlistId: String) {
        val (playlist, songs) = when (playlistId) {
            "default" -> Playlist(id = "default", name = "默认列表", songs = list.defaultList) to list.defaultList.orEmpty()
            "love" -> Playlist(id = "love", name = "我的收藏", songs = list.loveList) to list.loveList.orEmpty()
            else -> {
                val p = list.userList.orEmpty().find { it.id == playlistId }
                if (p != null) p to p.songs.orEmpty()
                else null to emptyList()
            }
        }
        if (playlist == null) {
            _uiState.value = _uiState.value.copy(isLoading = false, error = "歌单不存在")
        } else {
            playlistCoverRepository.ensureLoaded(playlist)
            _uiState.value = _uiState.value.copy(
                playlist = playlist,
                songs = songs,
                isUserList = playlistId != "default" && playlistId != "love",
                isLoading = false
            )
        }
    }

    private suspend fun loadFromServer(source: String, playlistId: String) {
        runCatching {
            val resp = ApiClient.getMusicApi().getSongListDetail(source, playlistId, page = 1)
            val info = resp.info
            Playlist(
                id = playlistId,
                source = source,
                name = info?.name ?: resp.source,
                img = info?.img,
                desc = info?.desc,
                author = info?.author,
                playCountStr = info?.playCount,
                songs = resp.list
            ) to resp.list.orEmpty()
        }.fold(
            onSuccess = { (playlist, songs) ->
                playlistCoverRepository.ensureLoaded(playlist)
                _uiState.value = _uiState.value.copy(playlist = playlist, songs = songs, isLoading = false)
            },
            onFailure = { e ->
                _uiState.value = _uiState.value.copy(isLoading = false, error = e.message)
            }
        )
    }

    /** 从我的歌单移除单曲（以服务端删除结果为准更新本地列表） */
    fun removeSong(song: MusicInfo) {
        val state = _uiState.value
        val pid = state.playlist?.id ?: return
        viewModelScope.launch {
            val ok = userRepository.removeFromUserList(pid, listOf(song))
            if (ok) {
                _uiState.value = _uiState.value.copy(
                    songs = state.songs.filterNot { it.listId == song.listId || it.songId == song.songId }
                )
            } else {
                _uiState.value = _uiState.value.copy(error = "移除失败，请稍后重试")
            }
        }
    }

    /** 重命名我的歌单 */
    fun renamePlaylist(newName: String, onDone: (Boolean) -> Unit = {}) {
        val state = _uiState.value
        val pid = state.playlist?.id ?: return
        if (newName.isBlank()) return
        viewModelScope.launch {
            runCatching { userRepository.renamePlaylist(pid, newName) }
                .onSuccess {
                    _uiState.value = state.copy(playlist = state.playlist?.copy(name = newName))
                    onDone(true)
                }
                .onFailure { onDone(false) }
        }
    }

    /** 删除我的歌单 */
    fun deletePlaylist(onDone: (Boolean) -> Unit = {}) {
        val state = _uiState.value
        val pid = state.playlist?.id ?: return
        viewModelScope.launch {
            runCatching { userRepository.deletePlaylist(pid) }
                .onSuccess { onDone(true) }
                .onFailure { onDone(false) }
        }
    }

    fun clear() {
        loadJob?.cancel()
        _uiState.value = PlaylistDetailUiState()
    }

    /** 将当前歌单添加到用户的「我的歌单」列表 */
    fun addToUserList(onSuccess: () -> Unit = {}, onError: (String) -> Unit = {}) {
        val playlist = _uiState.value.playlist ?: return
        if (_uiState.value.addToUserListLoading) return
        
        _uiState.value = _uiState.value.copy(addToUserListLoading = true)
        
        viewModelScope.launch {
            runCatching {
                // 1. 获取用户当前的歌单列表
                val userListData = userRepository.getUserList()
                
                // 2. 检查是否已经存在（按 id + source 判断）
                val existsInUserList = userListData.userList.orEmpty().any { 
                    it.id == playlist.id && it.source == playlist.source
                }
                
                if (existsInUserList) {
                    throw Exception("该歌单已在您的列表中")
                }
                
                // 3. 添加到用户歌单列表（最新收藏的歌单排最前面，与歌单内歌曲顺序一致）
                val newList = (listOf(playlist) + userListData.userList.orEmpty()).take(200)
                userRepository.saveUserList(userListData.copy(userList = newList))
                
                // 4. 更新 UI 状态
                _uiState.value = _uiState.value.copy(isPlayingListAdded = true)
                
                onSuccess()
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(addToUserListLoading = false)
                onError(e.message ?: "添加失败")
            }
        }
    }
}
