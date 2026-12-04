package top.boluofan.musictv.data.repository

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import top.boluofan.musictv.data.model.MusicInfo
import javax.inject.Inject
import javax.inject.Singleton

data class AllSongsCacheState(
    val songs: List<MusicInfo> = emptyList(),
    val isLoading: Boolean = false,
    val isComplete: Boolean = false,
    val error: String? = null,
    val generation: Int = 0
)

/**
 * 应用级「全部曲库」缓存。/api/user/list 已一次性返回全量歌曲并可内嵌在歌单里，
 * 这里合并 default/love/自定义/temp 并按 listId 去重保序，供首页虚拟歌单与详情页共用。
 * generation 用于在切服务器/登出后作废旧任务，避免旧数据写回。
 */
@Singleton
class AllSongsCache @Inject constructor(
    private val userRepository: UserRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var loadJob: Job? = null
    @Volatile
    private var generation = 0

    private val _state = MutableStateFlow(AllSongsCacheState())
    val state: StateFlow<AllSongsCacheState> = _state.asStateFlow()

    /** 幂等：已在加载或已完成时不再重复请求 */
    fun ensureLoading() {
        if (loadJob?.isActive == true || _state.value.isComplete) return
        startLoad()
    }

    fun refresh() {
        invalidate()
        startLoad()
    }

    fun invalidate() {
        loadJob?.cancel()
        loadJob = null
        generation++
        _state.value = AllSongsCacheState(generation = generation)
    }

    private fun startLoad() {
        val gen = generation
        _state.value = _state.value.copy(isLoading = true, error = null, generation = gen)
        loadJob = scope.launch {
            runCatching { userRepository.getUserList() }.fold(
                onSuccess = { list ->
                    val songs = buildAllSongs(list)
                    mutex.withLock {
                        if (gen == generation) {
                            _state.value = AllSongsCacheState(
                                songs = songs,
                                isLoading = false,
                                isComplete = true,
                                generation = gen
                            )
                        }
                    }
                },
                onFailure = { e ->
                    mutex.withLock {
                        if (gen == generation) {
                            _state.value = _state.value.copy(
                                isLoading = false,
                                error = e.message,
                                generation = gen
                            )
                        }
                    }
                }
            )
        }
    }

    private fun buildAllSongs(list: top.boluofan.musictv.data.model.ListData): List<MusicInfo> {
        val all = mutableListOf<MusicInfo>()
        list.defaultList?.let { all.addAll(it) }
        list.loveList?.let { all.addAll(it) }
        list.userList.orEmpty().forEach { playlist -> playlist.songs?.let { all.addAll(it) } }
        list.tempList?.let { all.addAll(it) }
        // 按 source_songId 去重保序：listId 是歌单条目 id，同一首歌在不同歌单里 id 不同，
        // 用它去重会重复；source_songId 才是歌曲本身的稳定标识。
        val seen = HashSet<String>()
        return all.filter { song ->
            val key = "${song.source.orEmpty()}_${song.songId}"
            if (song.songId.isBlank()) true else seen.add(key)
        }
    }
}
