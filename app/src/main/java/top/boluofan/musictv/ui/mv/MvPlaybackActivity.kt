package top.boluofan.musictv.ui.mv

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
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
import top.boluofan.musictv.ui.theme.PlayerColors
import top.boluofan.musictv.ui.player.SeekBar
import top.boluofan.musictv.ui.player.TransportButton
import top.boluofan.musictv.ui.player.formatTime
import top.boluofan.musictv.ui.theme.TvTheme
import javax.inject.Inject

@UnstableApi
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

        // 所有 MV 默认直连上游 CDN。只有请求 LXServer 代理时才附加 LXServer 登录凭据。
        // 这样既支持直连 HLS 的子分片，也避免把 x-user-token 泄露给第三方 CDN。
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (iPhone; CPU iPhone OS 18_6_2 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.6 Mobile/15E148 Safari/604.1")
            .setConnectTimeoutMs(20_000)
            .setReadTimeoutMs(30_000)
        val resolvingFactory = ResolvingDataSource.Factory(httpFactory) { dataSpec ->
            val requestUri = dataSpec.uri
            val requestHeaders = if (ApiClient.isMvProxyUrl(requestUri.toString())) {
                ApiClient.getMvProxyAuthHeaders()
            } else {
                buildMap {
                    put("Accept", "*/*")
                    // 网页抓包没有 Referer；Range / Accept-Encoding 由 Media3 的 HTTP DataSource 自动管理。
                    if (requestUri.host?.equals("tencentmusic.com", true) == true ||
                        requestUri.host?.endsWith(".tencentmusic.com", true) == true
                    ) {
                        put("Accept-Language", "zh-CN,zh-Hans;q=0.9")
                    }
                }
            }
            dataSpec.buildUpon().setHttpRequestHeaders(requestHeaders).build()
        }
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(resolvingFactory))
            .build()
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
    // 记录当前已加载的队列项：切换 MV 时从头播放，切换清晰度时保留进度
    var loadedQueueIndex by remember { mutableIntStateOf(-1) }
    var showQueue by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }
    var interactionCount by remember { mutableIntStateOf(0) }
    var didSeekDuringPress by remember { mutableStateOf(false) }
    val rootFocus = remember { FocusRequester() }
    val playPauseFocus = remember { FocusRequester() }
    val queueFocus = remember { FocusRequester() }
    val queueListState = rememberLazyListState(initialFirstVisibleItemIndex = startIndex.coerceIn(0, (queue.size - 1).coerceAtLeast(0)))

    BackHandler {
        when {
            showQueue -> showQueue = false
            showControls -> showControls = false
            else -> onBack()
        }
    }

    LaunchedEffect(showControls, showQueue, interactionCount, isPlaying) {
        if (showControls && isPlaying && !showQueue) {
            delay(10_000)
            showControls = false
        }
    }
    LaunchedEffect(showControls, showQueue) {
        if (showQueue) {
            delay(100)
            runCatching { queueFocus.requestFocus() }
        } else if (showControls) {
            delay(100)
            runCatching { playPauseFocus.requestFocus() }
        } else {
            // 控制栏隐藏时由根容器接收遥控器按键，避免焦点停留在已隐藏的按钮上
            delay(100)
            runCatching { rootFocus.requestFocus() }
        }
    }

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
            override fun onPlayerError(playbackException: androidx.media3.common.PlaybackException) {
                val failedItem = player.currentMediaItem
                val failedUri = failedItem?.localConfiguration?.uri
                val failedUrl = failedUri?.toString().orEmpty()
                val isHttpsDirectUrl = failedUri?.scheme.equals("https", ignoreCase = true) &&
                    !ApiClient.isMvProxyUrl(failedUrl)

                if (isHttpsDirectUrl) {
                    // 直连失败时只回退一次到原有代理链路；代理本身失败则展示错误，不循环重试。
                    val fallbackItem = MediaItem.Builder()
                        .setUri(ApiClient.getMvProxyUrl(failedUrl))
                        .apply {
                            failedItem?.localConfiguration?.mimeType?.let { setMimeType(it) }
                        }
                        .build()
                    error = null
                    player.setMediaItem(fallbackItem, player.currentPosition.coerceAtLeast(0L))
                    player.prepare()
                    player.playWhenReady = true
                } else {
                    error = "视频播放失败：${playbackException.errorCodeName}"
                }
            }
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
        val isNewQueueItem = loadedQueueIndex != currentIndex
        val resumeAt = if (isNewQueueItem) 0L else player.currentPosition
        if (isNewQueueItem) {
            loadedQueueIndex = currentIndex
            position = 0L
            duration = 0L
        }
        val hls = mv.streamType.equals("hls", true) || upstream.substringBefore('?').endsWith(".m3u8", true)
        val upstreamUri = android.net.Uri.parse(upstream)
        // HTTPS 原始地址直接交给 Media3；非 HTTPS 地址保留代理路径。
        val playbackUrl = if (upstreamUri.scheme.equals("https", true)) upstream else ApiClient.getMvProxyUrl(upstream)
        val item = MediaItem.Builder().setUri(playbackUrl).apply { if (hls) setMimeType(MimeTypes.APPLICATION_M3U8) }.build()
        player.setMediaItem(item, resumeAt); player.prepare(); player.playWhenReady = true
    }

    Box(
        Modifier.fillMaxSize()
            .background(PlayerColors.Background)
            .onPreviewKeyEvent { event ->
                when (event.type) {
                    KeyEventType.KeyDown -> {
                        interactionCount++
                        when (event.key) {
                            Key.Back -> {
                                when {
                                    showQueue -> { showQueue = false; true }
                                    showControls -> { showControls = false; true }
                                    else -> false
                                }
                            }
                            Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause -> { if (isPlaying) player.pause() else player.play(); true }
                            Key.MediaNext, Key.MediaSkipForward -> { if (currentIndex < queue.lastIndex) currentIndex++; true }
                            Key.MediaPrevious, Key.MediaSkipBackward -> { if (currentIndex > 0) currentIndex--; true }
                            Key.DirectionLeft, Key.DirectionRight -> {
                                if (!showControls) {
                                    if (event.nativeKeyEvent.repeatCount > 0) {
                                        didSeekDuringPress = true
                                        player.seekTo((position + if (event.key == Key.DirectionLeft) -10_000L else 10_000L).coerceIn(0L, duration.coerceAtLeast(0L)))
                                    }
                                    true
                                } else false
                            }
                            Key.DirectionUp, Key.DirectionDown, Key.DirectionCenter, Key.Enter -> {
                                if (!showControls) { showControls = true; true } else false
                            }
                            else -> false
                        }
                    }
                    KeyEventType.KeyUp -> {
                        if (!showControls && (event.key == Key.DirectionLeft || event.key == Key.DirectionRight)) {
                            if (!didSeekDuringPress) {
                                if (event.key == Key.DirectionLeft && currentIndex > 0) currentIndex--
                                else if (event.key == Key.DirectionRight && currentIndex < queue.lastIndex) currentIndex++
                            }
                            didSeekDuringPress = false
                            true
                        } else false
                    }
                    else -> false
                }
            }
            .focusRequester(rootFocus)
            .focusable()
    ) {
        AndroidView(
            factory = { context -> PlayerView(context).apply { this.player = player; useController = false; resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT; setShutterBackgroundColor(android.graphics.Color.BLACK) } },
            update = { it.player = player },
            modifier = Modifier.fillMaxSize()
        )

        if (currentDetail == null && error == null) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
        if (error != null) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(error.orEmpty(), color = Color.White, fontSize = 18.sp)
            Text("返回", color = PlayerColors.TextPrimary, modifier = Modifier.tvFocusable(onClick = onBack).padding(16.dp))
        }

        AnimatedVisibility(
            visible = showControls && !showQueue,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopStart).padding(16.dp)
        ) {
            TransportButton(
                icon = Icons.Rounded.Close,
                contentDescription = "退出 MV",
                onClick = onBack
            )
        }

        AnimatedVisibility(
            visible = showControls && !showQueue,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopStart).padding(start = 88.dp, top = 22.dp, end = 48.dp)
        ) {
            Column {
                Text(currentDetail?.name?.takeIf { it.isNotBlank() } ?: currentItem?.name.orEmpty().ifBlank { "MV 播放器" },
                    color = PlayerColors.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(currentDetail?.artist?.takeIf { it.isNotBlank() } ?: currentItem?.artist.orEmpty(),
                    color = PlayerColors.TextSecondary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        AnimatedVisibility(
            visible = showControls && !showQueue,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .background(PlayerColors.BarBackgroundBrush)
                    .padding(horizontal = 48.dp, vertical = 16.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(formatTime(position), fontSize = 12.sp, color = PlayerColors.TextTertiary)
                    SeekBar(
                        progress = if (duration > 0) position.toFloat() / duration else 0f,
                        onSeekBy = { delta -> player.seekTo((player.currentPosition + delta).coerceIn(0L, duration.coerceAtLeast(0L))) },
                        onSeekTo = { ratio -> player.seekTo((ratio * duration).toLong().coerceIn(0L, duration.coerceAtLeast(0L))) },
                        modifier = Modifier.weight(1f)
                    )
                    Text(formatTime(duration), fontSize = 12.sp, color = PlayerColors.TextTertiary)
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    TransportButton(Icons.Rounded.SkipPrevious, "上一首", { if (currentIndex > 0) currentIndex-- })
                    TransportButton(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        if (isPlaying) "暂停" else "播放", { if (isPlaying) player.pause() else player.play() },
                        isLarge = true, focusRequester = playPauseFocus)
                    TransportButton(Icons.Rounded.SkipNext, "下一首", { if (currentIndex < queue.lastIndex) currentIndex++ })
                    qualityEntries.forEach { entry ->
                        QualityButton(label = "${entry.key}P", selected = activeQuality == entry.key) { selectedQuality = entry.key }
                    }
                    TransportButton(Icons.AutoMirrored.Rounded.QueueMusic, "播放列表", { showQueue = true })
                }
            }
        }

        AnimatedVisibility(
            visible = showQueue,
            enter = slideInHorizontally { -it },
            exit = slideOutHorizontally { -it },
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            Column(
                Modifier.fillMaxHeight().width(400.dp)
                    .background(PlayerColors.QueueBackground)
                    .padding(16.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("播放列表", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = PlayerColors.TextPrimary)
                    TransportButton(Icons.Rounded.Close, "关闭", { showQueue = false })
                }
                Text("共 ${queue.size} 个 MV", fontSize = 13.sp, color = PlayerColors.TextMuted)
                Spacer(Modifier.height(12.dp))
                LazyColumn(state = queueListState, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(queue) { index, item ->
                        val selected = index == currentIndex
                        var focused by remember { mutableStateOf(false) }
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                .background(when { selected -> PlayerColors.RowCurrent; focused -> PlayerColors.RowFocused; else -> Color.Transparent })
                                .then(if (selected) Modifier.focusRequester(queueFocus) else Modifier)
                                .onFocusChanged { focused = it.isFocused }
                                .clickable { currentIndex = index }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(item.name.ifBlank { "MV ${index + 1}" }, fontSize = 14.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) PlayerColors.TextPrimary else PlayerColors.TextSecondary,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(item.artist, fontSize = 12.sp, color = PlayerColors.TextMuted,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QualityButton(label: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Text(
        label,
        color = if (selected || focused) PlayerColors.TextPrimary else PlayerColors.TextSecondary,
        fontSize = 13.sp,
        modifier = Modifier.clip(RoundedCornerShape(18.dp))
            .background(if (selected || focused) PlayerColors.ControlBgFocused else PlayerColors.ControlBg)
            .onFocusChanged { focused = it.isFocused }
            .tvFocusable(onClick = onClick, cornerRadius = 18.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    )
}
