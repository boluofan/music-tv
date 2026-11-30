package top.boluofan.musictv.ui.mv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.boluofan.musictv.data.model.DiscoverMv
import top.boluofan.musictv.ui.components.CoverImage
import top.boluofan.musictv.ui.components.sourceLabel
import top.boluofan.musictv.ui.components.tvFocusable

private val MV_SOURCE_OPTIONS = listOf("all", "wy", "kw", "tx")
private val MV_AREA_OPTIONS = listOf("" to "全部", "内地" to "内地", "港台" to "港台", "欧美" to "欧美", "日本" to "日本", "韩国" to "韩国")
private val MV_CHANNEL_OPTIONS = listOf("first" to "最新 MV", "toplist" to "MV 排行榜", "exclusive" to "网易出品")

@Composable
fun MvCenterScreen(
    viewModel: MvCenterViewModel = hiltViewModel(),
    onPlayQueue: (List<DiscoverMv>, Int) -> Unit = { _, _ -> }
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val searchFocus = androidx.compose.runtime.remember { FocusRequester() }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("MV 专区", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.width(330.dp).clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(24.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicTextField(
                        value = state.query,
                        onValueChange = viewModel::onQueryChanged,
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { viewModel.search() }),
                        decorationBox = { inner ->
                            Box {
                                if (state.query.isBlank()) Text("搜索歌名或歌手…", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f), fontSize = 14.sp)
                                inner()
                            }
                        },
                        modifier = Modifier.weight(1f).focusRequester(searchFocus)
                    )
                    Text(
                        "搜索",
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.tvFocusable(onClick = viewModel::search).padding(start = 12.dp)
                    )
                }
                Text(
                    "↻",
                    fontSize = 22.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.tvFocusable(onClick = viewModel::refresh).padding(8.dp)
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        Row(modifier = Modifier.weight(1f)) {
            Column(
                modifier = Modifier.width(88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MV_SOURCE_OPTIONS.forEach { source ->
                    MvFilterChip(
                        text = if (source == "all") "全部" else sourceLabel(source),
                        selected = state.source == source,
                        modifier = Modifier.fillMaxWidth()
                    ) { viewModel.selectSource(source) }
                }
            }

            Spacer(Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.supportsArea) {
                        Text("地区：", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f), fontSize = 14.sp)
                        MV_AREA_OPTIONS.forEach { (code, label) ->
                            MvFilterChip(label, state.area == code) { viewModel.selectArea(code) }
                        }
                    }
                }
                if (state.supportsChannel) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("频道：", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f), fontSize = 14.sp)
                        MV_CHANNEL_OPTIONS.forEach { (code, label) ->
                            MvFilterChip(label, state.channel == code) { viewModel.selectChannel(code) }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("搜索类型：", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), fontSize = 13.sp)
                    MvFilterChip("歌名", state.searchMode == MvSearchMode.SONG) { viewModel.selectSearchMode(MvSearchMode.SONG) }
                    MvFilterChip("歌手", state.searchMode == MvSearchMode.ARTIST) { viewModel.selectSearchMode(MvSearchMode.ARTIST) }
                }

                when {
                    state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                    state.error != null && state.mvs.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("加载失败：${state.error}", color = MaterialTheme.colorScheme.error)
                    }
                    else -> {
                        LazyColumn(
                            state = listState,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp)
                        ) {
                            val rows = state.mvs.chunked(3)
                            items(rows.size) { rowIndex ->
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    rows[rowIndex].forEach { mv ->
                                        val index = state.mvs.indexOfFirst { it.source == mv.source && it.id == mv.id }
                                        MvCard(mv, Modifier.weight(1f)) { onPlayQueue(state.mvs, index) }
                                    }
                                    repeat((3 - rows[rowIndex].size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                            if (state.mvs.isEmpty()) {
                                item {
                                    Box(Modifier.fillMaxWidth().padding(36.dp), contentAlignment = Alignment.Center) {
                                        Text(if (state.isSearchResult) "没有找到相关 MV" else "暂无 MV", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                                    }
                                }
                            }
                            if (!state.isSearchResult && state.mvs.isNotEmpty() && state.hasMore) {
                                item {
                                    Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                        Text(
                                            if (state.isLoadingMore) "加载中…" else "＋ 加载更多 MV",
                                            color = MaterialTheme.colorScheme.primary,
                                            fontSize = 15.sp,
                                            modifier = Modifier.tvFocusable(onClick = viewModel::loadMore).padding(horizontal = 24.dp, vertical = 10.dp)
                                        )
                                    }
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
    onClick: () -> Unit
) {
    Text(
        text = text,
        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        fontSize = 13.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        modifier = modifier.clip(RoundedCornerShape(18.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
            .tvFocusable(onClick = onClick, cornerRadius = 18.dp)
            .padding(horizontal = 13.dp, vertical = 8.dp)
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
        Box(
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(9.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            CoverImage(url = mv.img, contentDescription = mv.name, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(7.dp))
        Text(mv.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(mv.artist.orEmpty(), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
