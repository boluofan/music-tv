package top.boluofan.musictv.ui.mv

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import top.boluofan.musictv.data.api.ApiClient
import top.boluofan.musictv.data.model.MvPlayDetail
import top.boluofan.musictv.domain.PlayerController
import top.boluofan.musictv.ui.components.tvFocusable
import top.boluofan.musictv.ui.theme.TvTheme
import javax.inject.Inject

@AndroidEntryPoint
class MvPlaybackActivity : ComponentActivity() {
    @Inject lateinit var playerController: PlayerController
    private var wasMusicPlaying = false
    private var exoPlayer: ExoPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        wasMusicPlaying = savedInstanceState?.getBoolean(STATE_RESUME_MUSIC) ?: playerController.state.value.isPlaying
        if (wasMusicPlaying) playerController.pause()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (android.view.View.SYSTEM_UI_FLAG_FULLSCREEN or android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)

        val headers = buildMap {
            ApiClient.authInterceptor.token?.let { put("x-user-token", it) }
            ApiClient.authInterceptor.username?.let { put("x-user-name", it) }
        }
        val httpFactory = DefaultHttpDataSource.Factory().setDefaultRequestProperties(headers).setConnectTimeoutMs(20_000).setReadTimeoutMs(30_000)
        val player = ExoPlayer.Builder(this).setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory)).build()
        exoPlayer = player

        val ids = intent.getStringArrayListExtra(EXTRA_QUEUE_IDS).orEmpty()
        val sources = intent.getStringArrayListExtra(EXTRA_QUEUE_SOURCES).orEmpty()
        val names = intent.getStringArrayListExtra(EXTRA_QUEUE_NAMES).orEmpty()
        val artists = intent.getStringArrayListExtra(EXTRA_QUEUE_ARTISTS).orEmpty()
        val queue = if (ids.isNotEmpty() && ids.size == sources.size) ids.indices.map { i ->
            MvQueueItem(sources[i], ids[i], names.getOrNull(i).orEmpty(), artists.getOrNull(i).orEmpty())
        } else listOf(MvQueueItem(intent.getStringExtra(EXTRA_SOURCE).orEmpty(), intent.getStringExtra(EXTRA_ID).orEmpty(), intent.getStringExtra(EXTRA_NAME).orEmpty(), intent.getStringExtra(EXTRA_ARTIST).orEmpty()))
        val startIndex = intent.getIntExtra(EXTRA_QUEUE_INDEX, 0).coerceIn(0, (queue.size - 1).coerceAtLeast(0))

        setContent { TvTheme { MvPlaybackScreen(queue, startIndex, player) { finish() } } }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(STATE_RESUME_MUSIC, wasMusicPlaying)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        exoPlayer?.release()
        exoPlayer = null
        if (isFinishing && wasMusicPlaying) playerController.resume()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_SOURCE = "mv_source"
        const val EXTRA_ID = "mv_id"
        const val EXTRA_NAME = "mv_name"
        const val EXTRA_ARTIST = "mv_artist"
        const val EXTRA_QUEUE_IDS = "mv_queue_ids"
        const val EXTRA_QUEUE_SOURCES = "mv_queue_sources"
        const val EXTRA_QUEUE_NAMES = "mv_queue_names"
        const val EXTRA_QUEUE_ARTISTS = "mv_queue_artists"
        const val EXTRA_QUEUE_INDEX = "mv_queue_index"
        private const val STATE_RESUME_MUSIC = "resume_music_after_mv"
    }
}

private data class MvQueueItem(val source: String, val id: String, val name: String, val artist: String)

@Composable
private fun MvPlaybackScreen(queue: List<MvQueueItem>, startIndex: Int, player: ExoPlayer, onBack: () -> Unit) {
    var currentIndex by remember { mutableIntStateOf(startIndex) }
    val currentItem = queue.getOrNull(currentIndex)
    val source = currentItem?.source.orEmpty()
    val id = currentItem?.id.orEmpty()
    var detail by remember { mutableStateOf<MvPlayDetail?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var selectedQuality by remember { mutableStateOf("") }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var showQueue by remember { mutableStateOf(false) }
    val firstControl = remember { FocusRequester() }
    val queueState = rememberLazyListState(initialFirstVisibleItemIndex = startIndex.coerceIn(0, (queue.size - 1).coerceAtLeast(0)))

    BackHandler { if (showQueue) showQueue = false else onBack() }
    LaunchedEffect(Unit) { runCatching { firstControl.requestFocus() } }

    LaunchedEffect(source, id) {
        detail = null; error = null; selectedQuality = ""
        if (source.isBlank() || id.isBlank()) { error = "MV 参数不完整"; return@LaunchedEffect }
        runCatching { ApiClient.getMusicApi().getMvPlayUrl(source, id) }
            .onSuccess { response -> detail = response.detail; if (response.detail == null) error = response.error ?: "服务端没有返回可播放地址" }
            .onFailure { error = it.message ?: "MV 地址获取失败" }
    }

    DisposableEffect(player, currentIndex, queue.size) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) duration = player.duration.coerceAtLeast(0L)
                else if (playbackState == Player.STATE_ENDED && currentIndex < queue.lastIndex) currentIndex++
            }
            override fun onPlayerError(playbackException: androidx.media3.common.PlaybackException) { error = "视频播放失败：${playbackException.errorCodeName}" }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    LaunchedEffect(player) {
        while (isActive) { position = player.currentPosition.coerceAtLeast(0L); duration = player.duration.coerceAtLeast(0L); delay(500) }
    }

    val currentDetail = detail
    val qualityEntries = currentDetail?.brs?.entries?.sortedByDescending { it.key.toIntOrNull() ?: 0 }.orEmpty()
    val activeQuality = selectedQuality.ifBlank { qualityEntries.firstOrNull { it.value == currentDetail?.url }?.key ?: qualityEntries.firstOrNull()?.key.orEmpty() }
    val selectedUrl = qualityEntries.firstOrNull { it.key == activeQuality }?.value ?: currentDetail?.url

    LaunchedEffect(currentDetail?.id, selectedUrl, currentDetail?.streamType) {
        val mv = currentDetail ?: return@LaunchedEffect
        val upstream = selectedUrl ?: return@LaunchedEffect
        val resumeAt = if (player.currentMediaItem != null) player.currentPosition else 0L
        val proxyUrl = ApiClient.getMvProxyUrl(upstream)
        val hls = mv.streamType.equals("hls", true) || upstream.substringBefore('?').endsWith(".m3u8", true)
        val item = MediaItem.Builder().setUri(proxyUrl).apply { if (hls) setMimeType(MimeTypes.APPLICATION_M3U8) }.build()
        player.setMediaItem(item, resumeAt); player.prepare(); player.playWhenReady = true
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { context -> PlayerView(context).apply { this.player = player; useController = false; resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT; setShutterBackgroundColor(android.graphics.Color.BLACK) } },
            update = { it.player = player },
            modifier = Modifier.fillMaxSize()
        )
        Column(Modifier.align(Alignment.TopStart).fillMaxWidth().background(Color.Black.copy(alpha = 0.62f)).padding(horizontal = 42.dp, vertical = 20.dp)) {
            Text(currentDetail?.name?.takeIf { it.isNotBlank() } ?: currentItem?.name.orEmpty().ifBlank { "MV 播放器" }, color = Color.White, fontSize = 24.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1)
            Text(currentDetail?.artist?.takeIf { it.isNotBlank() } ?: currentItem?.artist.orEmpty(), color = Color.White.copy(alpha = 0.72f), fontSize = 15.sp, maxLines = 1)
        }
        if (currentDetail == null && error == null) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
        if (error != null) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(error.orEmpty(), color = Color.White, fontSize = 18.sp)
            Text("返回", color = Color.White, modifier = Modifier.tvFocusable(onClick = onBack).padding(16.dp))
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.78f)).padding(horizontal = 42.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(formatMvTime(position), color = Color.White, fontSize = 13.sp)
                Spacer(Modifier.width(14.dp))
                Box(
                    Modifier.weight(1f).height(22.dp).focusRequester(firstControl)
                        .onKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) false else when (event.key) {
                                Key.DirectionLeft -> { player.seekTo((position - 10_000).coerceAtLeast(0)); true }
                                Key.DirectionRight -> { player.seekTo((position + 10_000).coerceAtMost(duration)); true }
                                else -> false
                            }
                        }.focusable(),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.25f))) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(if (duration > 0) (position.toFloat()/duration).coerceIn(0f,1f) else 0f).background(MaterialTheme.colorScheme.primary))
                    }
                }
                Spacer(Modifier.width(14.dp))
                Text(formatMvTime(duration), color = Color.White, fontSize = 13.sp)
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("清晰度", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                    qualityEntries.forEach { entry ->
                        Text("${entry.key}P", color = if (activeQuality == entry.key) MaterialTheme.colorScheme.primary else Color.White,
                            modifier = Modifier.tvFocusable(onClick = { selectedQuality = entry.key }).padding(horizontal = 12.dp, vertical = 10.dp))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    MvControl("上一首", currentIndex > 0, { currentIndex-- })
                    MvControl(if (isPlaying) "暂停" else "播放", true, { if (isPlaying) player.pause() else player.play() }, firstControl)
                    MvControl("下一首", currentIndex < queue.lastIndex, { if (currentIndex < queue.lastIndex) currentIndex++ })
                    MvControl("播放列表 ${queue.size}", true, { showQueue = !showQueue })
                    MvControl("退出 MV", true, onBack)
                }
            }
        }

        if (showQueue) {
            Column(Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.34f).background(Color(0xEE151515)).padding(18.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("播放列表（${queue.size}）", color = Color.White, fontSize = 19.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    Text("关闭", color = MaterialTheme.colorScheme.primary, modifier = Modifier.tvFocusable(onClick = { showQueue = false }).padding(8.dp))
                }
                LazyColumn(state = queueState, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(queue) { index, item ->
                        val selected = index == currentIndex
                        Text(
                            "${if (selected) "▶ " else ""}${item.name.ifBlank { "MV ${index + 1}" }}\n${item.artist}",
                            color = if (selected) MaterialTheme.colorScheme.primary else Color.White,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                .background(if (selected) Color.White.copy(alpha = 0.12f) else Color.Transparent)
                                .tvFocusable(onClick = { currentIndex = index }).padding(12.dp),
                            maxLines = 2
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MvControl(label: String, enabled: Boolean, onClick: () -> Unit, requester: FocusRequester? = null) {
    Text(
        label,
        color = if (enabled) Color.White else Color.White.copy(alpha = 0.3f),
        modifier = Modifier.then(if (requester != null) Modifier.focusRequester(requester) else Modifier)
            .clip(RoundedCornerShape(10.dp))
            .background(if (enabled) Color.White.copy(alpha = 0.12f) else Color.Transparent)
            .tvFocusable(onClick = { if (enabled) onClick() }, focusedFill = true)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    )
}

private fun formatMvTime(millis: Long): String {
    if (millis <= 0L) return "00:00"
    val seconds = millis / 1000
    return "%02d:%02d".format(seconds / 60, seconds % 60)
}
