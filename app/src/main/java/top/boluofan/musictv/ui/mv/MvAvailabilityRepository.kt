package top.boluofan.musictv.ui.mv

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import top.boluofan.musictv.data.api.ApiClient
import top.boluofan.musictv.data.model.MusicInfo
import top.boluofan.musictv.data.model.MvCheckInput
import top.boluofan.musictv.data.model.MvCheckRequest
import top.boluofan.musictv.data.model.MvCheckResult

/**
 * All song rows share one short debounce queue. Visible rows are checked in batches
 * (up to LXServer's 60-song limit) instead of issuing one HTTP request per row.
 */
object MvAvailabilityRepository {
    @Volatile private var enabled: Boolean = false

    fun setEnabled(value: Boolean) {
        enabled = value
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val cache = mutableMapOf<String, MvCheckResult>()
    private val pending = linkedMapOf<String, Pair<MvCheckInput, CompletableDeferred<MvCheckResult?>>>()
    private var flushJob: Job? = null

    suspend fun checkAll(songs: List<MusicInfo>): List<Pair<MusicInfo, MvCheckResult>> {
        if (!enabled) return emptyList()
        return coroutineScope {
        songs.map { music -> async { music to check(music) } }
            .awaitAll()
            .mapNotNull { (music, result) -> result?.takeIf { it.hasMv == true }?.let { music to it } }
        }
    }

    suspend fun check(music: MusicInfo): MvCheckResult? {
        if (!enabled) return null
        val source = music.source.orEmpty().lowercase()
        if (source !in setOf("wy", "tx", "kg", "kw", "mg")) return null
        val songmid = music.songId.trim().replace(Regex("^(wy|tx|kg|kw|mg)_", RegexOption.IGNORE_CASE), "")
        if (songmid.isBlank()) return null
        val key = "$source:$songmid"

        if (music.hasMv == true || !music.mvId.isNullOrBlank()) {
            return MvCheckResult(hasMv = true, mvId = music.mvId, mvList = music.mvList)
        }
        if (music.hasMv == false) return MvCheckResult(hasMv = false)

        val deferred = mutex.withLock {
            cache[key]?.let { return it }
            pending[key]?.second ?: run {
                val wait = CompletableDeferred<MvCheckResult?>()
                pending[key] = MvCheckInput(
                    key = key,
                    source = source,
                    songmid = songmid,
                    name = music.name.orEmpty(),
                    singer = music.singer.orEmpty(),
                    mvId = music.mvId,
                    hasMv = music.hasMv
                ) to wait
                if (flushJob == null) {
                    flushJob = scope.launch {
                        delay(80)
                        flush()
                    }
                }
                wait
            }
        }
        return deferred.await()
    }

    private suspend fun flush() {
        val batch = mutex.withLock {
            val entries = pending.entries.take(60).map { it.key to it.value }
            entries.forEach { pending.remove(it.first) }
            flushJob = null
            entries
        }
        if (batch.isEmpty()) return

        try {
            val response = ApiClient.getMusicApi().checkSongsMv(
                MvCheckRequest(songs = batch.map { it.second.first })
            ).result.orEmpty()
            mutex.withLock {
                batch.forEach { (key, pair) ->
                    val result = response[key]
                    if (result != null) cache[key] = result
                    pair.second.complete(result)
                }
            }
        } catch (_: Throwable) {
            batch.forEach { it.second.second.complete(null) }
        }

        mutex.withLock {
            if (pending.isNotEmpty() && flushJob == null) {
                flushJob = scope.launch {
                    delay(40)
                    flush()
                }
            }
        }
    }
}
