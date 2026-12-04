package top.boluofan.musictv.ui.mv

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import top.boluofan.musictv.ui.theme.SelectedFocusBorder
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.boluofan.musictv.data.model.DiscoverMv
import top.boluofan.musictv.ui.components.CoverImage
import top.boluofan.musictv.ui.components.sourceLabel
import top.boluofan.musictv.ui.components.tvFocusable

private val MV_SOURCE_OPTIONS = listOf("all", "wy", "kw", "tx")
private val MV_AREA_OPTIONS = listOf("" to "全部", "内地" to "内地", "港台" to "港台", "欧美" to "欧美", "日本" to "日本", "韩国" to "韩国")
private val MV_CHANNEL_OPTIONS = listOf("first" to "最新 MV", "toplist" to "MV 排行榜", "exclusive" to "独家 MV")

@Composable
fun MvCenterScreen(
    viewModel: MvCenterViewModel = hiltViewModel(),
    onPlayQueue: (List<DiscoverMv>, Int) -> Unit = { _, _ -> }
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val areaRowState = rememberLazyListState()
    val channelRowState = rememberLazyListState()
    val filterScope = rememberCoroutineScope()

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 20.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("MV 专区", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .tvFocusable(cornerRadius = 18.dp, onClick = viewModel::refresh),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "刷新",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.width(88.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MV_SOURCE_OPTIONS.forEach { source ->
                        MvFilterChip(
                            text = if (source == "all") "全部" else sourceLabel(source),
                            selected = state.source == source,
                            modifier = Modifier.fillMaxWidth()
                        ) { viewModel.selectSource(source) }
                    }
                }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    if (state.supportsArea) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("地区：", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f), fontSize = 14.sp)
                            LazyRow(
                                state = areaRowState,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                            ) {
                                itemsIndexed(MV_AREA_OPTIONS) { index, (code, label) ->
                                    MvFilterChip(label, state.area == code, onFocused = {
                                        filterScope.launch { areaRowState.animateScrollToItem(index) }
                                    }) { viewModel.selectArea(code) }
                                }
                            }
                        }
                    }
                    if (state.supportsChannel) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("频道：", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f), fontSize = 14.sp)
                            LazyRow(
                                state = channelRowState,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                            ) {
                                itemsIndexed(MV_CHANNEL_OPTIONS) { index, (code, label) ->
                                    MvFilterChip(label, state.channel == code, onFocused = {
                                        filterScope.launch { channelRowState.animateScrollToItem(index) }
                                    }) { viewModel.selectChannel(code) }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    when {
                        state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                        state.error != null && state.mvs.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("加载失败：${state.error}", color = MaterialTheme.colorScheme.error)
                        }
                        else -> LazyColumn(
                            state = listState,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(top = 8.dp, bottom = 20.dp)
                        ) {
                            val rows = state.mvs.chunked(3)
                            items(rows.size) { rowIndex ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    rows[rowIndex].forEach { mv ->
                                        val index = state.mvs.indexOfFirst { it.source == mv.source && it.id == mv.id }
                                        MvCard(mv, Modifier.weight(1f)) { onPlayQueue(state.mvs, index) }
                                    }
                                    repeat((3 - rows[rowIndex].size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                            if (state.mvs.isEmpty()) item {
                                Box(Modifier.fillMaxWidth().padding(36.dp), contentAlignment = Alignment.Center) {
                                    Text("暂无 MV", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                                }
                            }
                            if (state.mvs.isNotEmpty() && state.hasMore) item {
                                Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                    Text(if (state.isLoadingMore) "加载中…" else "＋ 加载更多 MV", color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.tvFocusable(onClick = viewModel::loadMore).padding(12.dp))
                                }
                            }
                        }
                    }
                }
            }
        }


    }
}

@Composable
private fun MvFilterChip(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onFocused: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    Text(
        text = text,
        color = when {
            selected -> MaterialTheme.colorScheme.onPrimary
            isFocused -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        },
        fontSize = 13.sp,
        fontWeight = if (selected || isFocused) FontWeight.Bold else FontWeight.Normal,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                when {
                    selected -> MaterialTheme.colorScheme.primary
                    isFocused -> MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
            )
            .then(
                if (isFocused) Modifier.border(
                    3.dp,
                    if (selected) SelectedFocusBorder else MaterialTheme.colorScheme.primary,
                    RoundedCornerShape(14.dp)
                ) else Modifier
            )
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) onFocused?.invoke()
            }
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    )
}

@Composable
private fun MvCard(mv: DiscoverMv, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .tvFocusable(onClick = onClick, cornerRadius = 12.dp)
            .padding(5.dp)
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(9.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            CoverImage(url = mv.img, contentDescription = mv.name, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(7.dp))
        Text(mv.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(mv.artist.orEmpty(), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
