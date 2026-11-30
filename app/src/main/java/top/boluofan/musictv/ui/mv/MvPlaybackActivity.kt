package top.boluofan.musictv.ui.mv

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import top.boluofan.musictv.ui.theme.TvTheme
import javax.inject.Inject

@AndroidEntryPoint
class MvPlaybackActivity : ComponentActivity() {

    @Inject lateinit var playerController: PlayerController

    private var wasMusicPlaying = false
    private var exoPlayer: ExoPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        wasMusicPlaying = savedInstanceState?.getBoolean(STATE_RESUME_MUSIC)
            ?: playerController.state.value.isPlaying
        if (wasMusicPlaying) playerController.pause()

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            android.view.View.SYSTEM_UI_FLAG_FULLSCREEN
                or android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            )

        val headers = buildMap {
            ApiClient.authInterceptor.token?.let { put("x-user-token", it) }
            ApiClient.authInterceptor.username?.let { put("x-user-name", it) }
        }
        val httpFactory = DefaultHttpDataSource.Factory()
            .setDefaultRequestProperties(headers)
            .setConnectTimeoutMs(20_000)
            .setReadTimeoutMs(30_000)
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .build()
        exoPlayer = player

        val ids = intent.getStringArrayListExtra(EXTRA_QUEUE_IDS).orEmpty()
        val sources = intent.getStringArrayListExtra(EXTRA_QUEUE_SOURCES).orEmpty()
        val names = intent.getStringArrayListExtra(EXTRA_QUEUE_NAMES).orEmpty()
        val artists = intent.getStringArrayListExtra(EXTRA_QUEUE_ARTISTS).orEmpty()
        val queue = if (ids.isNotEmpty() && ids.size == sources.size) {
            ids.indices.map { index ->
                MvQueueItem(sources[index], ids[index], names.getOrNull(index).orEmpty(), artists.getOrNull(index).orEmpty())
            }
        } else {
            listOf(MvQueueItem(
                intent.getStringExtra(EXTRA_SOURCE).orEmpty(),
                intent.getStringExtra(EXTRA_ID).orEmpty(),
                intent.getStringExtra(EXTRA_NAME).orEmpty(),
                intent.getStringExtra(EXTRA_ARTIST).orEmpty()
            ))
        }
        val startIndex = intent.getIntExtra(EXTRA_QUEUE_INDEX, 0).coerceIn(0, (queue.size - 1).coerceAtLeast(0))

        setContent {
            TvTheme {
                MvPlaybackScreen(queue = queue, startIndex = startIndex, player = player, onBack = { finish() })
            }
        }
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

private data class MvQueueItem(
    val source: String,
    val id: String,
    val name: String,
    val artist: String
)

@Composable
private fun MvPlaybackScreen(
    queue: List<MvQueueItem>,
    startIndex: Int,
    player: ExoPlayer,
    onBack: () -> Unit
) {
    var currentIndex by remember { mutableIntStateOf(startIndex) }
    val currentItem = queue.getOrNull(currentIndex)
    val source = currentItem?.source.orEmpty()
    val id = currentItem?.id.orEmpty()
    val fallbackName = currentItem?.name.orEmpty()
    val fallbackArtist = currentItem?.artist.orEmpty()
    var detail by remember { mutableStateOf<MvPlayDetail?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var selectedQuality by remember { mutableStateOf("") }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }

    BackHandler(onBack = onBack)

    LaunchedEffect(source, id) {
        detail = null
        error = null
        selectedQuality = ""
        if (source.isBlank() || id.isBlank()) {
            error = "MV 参数不完整"
            return@LaunchedEffect
        }
        runCatching {
            ApiClient.getMusicApi().getMvPlayUrl(source, id)
        }.onSuccess { response ->
            detail = response.detail
            if (response.detail == null) {
                error = response.error ?: "服务端没有返回可播放地址"
            } else {
                error = null
            }
        }.onFailure {
            error = it.message ?: "MV 地址获取失败"
        }
    }

    DisposableEffect(player, currentIndex, queue.size) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    duration = player.duration.coerceAtLeast(0L)
                } else if (playbackState == Player.STATE_ENDED && currentIndex < queue.lastIndex) {
                    currentIndex += 1
                }
            }
            override fun onPlayerError(playbackException: androidx.media3.common.PlaybackException) {
                error = "视频播放失败：${playbackException.errorCodeName}"
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(player) {
        while (isActive) {
            position = player.currentPosition.coerceAtLeast(0L)
            duration = player.duration.coerceAtLeast(0L)
            delay(500)
        }
    }

    val currentDetail = detail
    val qualityEntries = currentDetail?.brs?.entries
        ?.sortedByDescending { it.key.toIntOrNull() ?: 0 }
        .orEmpty()
    val activeQuality = selectedQuality.ifBlank {
        qualityEntries.firstOrNull { it.value == currentDetail?.url }?.key
            ?: qualityEntries.firstOrNull()?.key.orEmpty()
    }
    val selectedUrl = qualityEntries.firstOrNull { it.key == activeQuality }?.value
        ?: currentDetail?.url

    LaunchedEffect(currentDetail?.id, selectedUrl, currentDetail?.streamType) {
        val mv = currentDetail ?: return@LaunchedEffect
        val upstream = selectedUrl ?: return@LaunchedEffect
        val resumeAt = if (player.currentMediaItem != null) player.currentPosition else 0L
        val proxyUrl = ApiClient.getMvProxyUrl(upstream)
        val isHls = mv.streamType.equals("hls", ignoreCase = true)
            || upstream.substringBefore('?').endsWith(".m3u8", ignoreCase = true)
        val mediaItem = MediaItem.Builder()
            .setUri(proxyUrl)
            .apply { if (isHls) setMimeType(MimeTypes.APPLICATION_M3U8) }
            .build()
        player.setMediaItem(mediaItem, resumeAt)
        player.prepare()
        player.playWhenReady = true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { context ->
                PlayerView(context).apply {
                    this.player = player
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = { it.player = player },
            modifier = Modifier.fillMaxSize()
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.62f))
                .padding(horizontal = 28.dp, vertical = 14.dp)
        ) {
            Text(
                text = currentDetail?.name?.takeIf { it.isNotBlank() } ?: fallbackName.ifBlank { "MV 播放器" },
                color = Color.White,
                fontSize = 20.sp,
                maxLines = 1
            )
            Text(
                text = currentDetail?.artist?.takeIf { it.isNotBlank() } ?: fallbackArtist,
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 13.sp,
                maxLines = 1
            )
        }

        if (currentDetail == null && error == null) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = Color.White
            )
        }

        if (error != null) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(error.orEmpty(), color = Color.White, fontSize = 18.sp)
                Spacer(Modifier.height(16.dp))
                Button(onClick = onBack) { Text("返回") }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.72f))
                .padding(horizontal = 28.dp, vertical = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(formatMvTime(position), color = Color.White, fontSize = 12.sp)
                Slider(
                    value = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f,
                    onValueChange = { ratio ->
                        if (duration > 0) player.seekTo((ratio * duration).toLong())
                    },
                    modifier = Modifier.weight(1f)
                )
                Text(formatMvTime(duration), color = Color.White, fontSize = 12.sp)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    qualityEntries.forEach { entry ->
                        TextButton(onClick = { selectedQuality = entry.key }) {
                            Text(
                                text = "${entry.key}P",
                                color = if (activeQuality == entry.key) MaterialTheme.colorScheme.primary else Color.White
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextButton(onClick = { if (currentIndex > 0) currentIndex -= 1 }, enabled = currentIndex > 0) {
                        Text("上一首")
                    }
                    Button(onClick = { if (isPlaying) player.pause() else player.play() }) {
                        Text(if (isPlaying) "暂停" else "播放")
                    }
                    TextButton(onClick = { if (currentIndex < queue.lastIndex) currentIndex += 1 }, enabled = currentIndex < queue.lastIndex) {
                        Text("下一首")
                    }
                    Button(onClick = onBack) { Text("退出 MV") }
                }
            }
        }
    }
}

private fun formatMvTime(millis: Long): String {
    if (millis <= 0L) return "00:00"
    val seconds = millis / 1000
    return "%02d:%02d".format(seconds / 60, seconds % 60)
}
