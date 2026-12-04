package top.boluofan.musictv.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.QrCode
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.verticalScroll
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.boluofan.musictv.data.model.AlbumItem
import top.boluofan.musictv.data.model.MusicInfo
import top.boluofan.musictv.data.model.Playlist
import top.boluofan.musictv.data.model.SearchArtistItem
import top.boluofan.musictv.ui.components.AddToPlaylistHost
import top.boluofan.musictv.ui.components.AddToPlaylistViewModel
import top.boluofan.musictv.ui.components.sourceLabel
import top.boluofan.musictv.ui.components.CoverImage
import top.boluofan.musictv.ui.components.PlaylistCover
import top.boluofan.musictv.ui.components.SongListItem
import top.boluofan.musictv.ui.components.generateQrBitmap
import top.boluofan.musictv.ui.navigation.DefaultFocusEffect
import top.boluofan.musictv.ui.navigation.ListBackToTopHandler
import top.boluofan.musictv.ui.navigation.RestoreFocusEffect
import top.boluofan.musictv.ui.navigation.ScreenFocusRestorer
import top.boluofan.musictv.ui.navigation.rememberScreenFocusRestorer
import top.boluofan.musictv.ui.navigation.restorableFocus
import top.boluofan.musictv.ui.theme.LocalUseSystemKeyboard
import top.boluofan.musictv.ui.theme.SelectedFocusBorder

private val SEARCH_SOURCES = listOf("tx", "kw", "kg", "wy", "mg")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    viewModel: SearchViewModel = hiltViewModel(),
    addToPlaylistViewModel: AddToPlaylistViewModel = hiltViewModel(),
    onSongClick: (List<MusicInfo>, Int) -> Unit = { _, _ -> },
    onArtistClick: (SearchArtistItem, String) -> Unit = { _, _ -> },
    onAlbumClick: (AlbumItem, String) -> Unit = { _, _ -> },
    onPlaylistClick: (Playlist) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val remoteUrl by viewModel.remoteUrl.collectAsStateWithLifecycle()
    val useSystemKeyboard = LocalUseSystemKeyboard.current
    var showKeyboard by remember { mutableStateOf(false) }
    var showQrDialog by remember { mutableStateOf(false) }
    val searchBoxFocus = remember { FocusRequester() }
    val keyboardFocus = remember { FocusRequester() }
    val listState = rememberLazyListState()
    var searchFocused by remember { mutableStateOf(false) }
    val restorer = rememberScreenFocusRestorer()

    LaunchedEffect(showKeyboard) {
        if (showKeyboard) runCatching { keyboardFocus.requestFocus() }
    }
    LaunchedEffect(Unit) {
        viewModel.remoteSubmitEvents.collect {
            showQrDialog = false
            showKeyboard = false
        }
    }
    DisposableEffect(Unit) {
        onDispose { viewModel.stopRemoteInput() }
    }

    RestoreFocusEffect(restorer)
    DefaultFocusEffect(restorer, searchBoxFocus)

    BackHandler(enabled = showKeyboard) {
        showKeyboard = false
        runCatching { searchBoxFocus.requestFocus() }
    }

    ListBackToTopHandler(
        listState = listState,
        topFocus = searchBoxFocus,
        topFocusHasFocus = searchFocused,
        jumpToTabBar = true,
        enabled = !showKeyboard
    )

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 48.dp, vertical = 24.dp)
    ) {
        if (!showKeyboard) {
            Text(
                text = "搜索",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(Modifier.height(12.dp))

            // 平台 + 类型（级联：选择的平台决定可搜索类型，反之选择类型决定可选平台）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SEARCH_SOURCES.filter { it in supportedSourcesForType(uiState.type) }) { code ->
                        FilterChip(
                            text = sourceLabel(code),
                            isSelected = uiState.source == code,
                            onClick = { viewModel.selectSource(code) }
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SearchType.entries.filter { it in supportedTypesForSource(uiState.source) }) { type ->
                        FilterChip(
                            text = type.label,
                            isSelected = uiState.type == type,
                            onClick = { viewModel.selectType(type) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }

        // 搜索框
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (searchFocused) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    )
                    .then(
                        if (searchFocused) Modifier.border(
                            3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)
                        ) else Modifier
                    )
                    .then(
                        if (useSystemKeyboard) Modifier
                        else Modifier
                            .focusRequester(searchBoxFocus)
                            .onFocusChanged { searchFocused = it.isFocused }
                            .clickable { showKeyboard = !showKeyboard }
                    )
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (useSystemKeyboard) {
                    // 系统键盘模式：搜索框为真实输入框，聚焦即弹出系统输入法，IME 搜索键提交
                    BasicTextField(
                        value = uiState.query,
                        onValueChange = viewModel::onQueryChanged,
                        singleLine = true,
                        textStyle = TextStyle(
                            fontSize = 20.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { viewModel.search() }),
                        decorationBox = { innerTextField ->
                            Box {
                                if (uiState.query.isEmpty()) {
                                    Text(
                                        text = "输入关键词...",
                                        fontSize = 20.sp,
                                        maxLines = 1,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                                    )
                                }
                                innerTextField()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(searchBoxFocus)
                            .onFocusChanged { searchFocused = it.isFocused }
                    )
                } else {
                    Text(
                        text = if (uiState.query.isEmpty()) "点击输入关键词..." else uiState.query,
                        fontSize = 20.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (uiState.query.isEmpty()) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                        else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (uiState.query.isNotEmpty()) {
                var clearFocused by remember { mutableStateOf(false) }
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "清空",
                    tint = if (clearFocused) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier
                        .padding(start = 12.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (clearFocused) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        )
                        .then(
                            if (clearFocused) Modifier.border(
                                3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp)
                            ) else Modifier
                        )
                        .onFocusChanged { clearFocused = it.isFocused }
                        .clickable { viewModel.clearSearch() }
                        .padding(horizontal = 10.dp, vertical = 14.dp)
                )
            }
            var qrFocused by remember { mutableStateOf(false) }
            Icon(
                imageVector = Icons.Rounded.QrCode,
                contentDescription = "扫码搜索",
                tint = if (qrFocused) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                modifier = Modifier
                    .padding(start = 12.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (qrFocused) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    )
                    .then(
                        if (qrFocused) Modifier.border(
                            3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp)
                        ) else Modifier
                    )
                    .onFocusChanged { qrFocused = it.isFocused }
                    .clickable {
                        viewModel.startRemoteInput()
                        showQrDialog = true
                    }
                    .padding(horizontal = 10.dp, vertical = 14.dp)
            )
        }

        // 系统键盘模式：联想词展示在搜索框下方（自定义模式的联想词在内置键盘浮层内）
        if (useSystemKeyboard && uiState.query.isNotEmpty() && uiState.tips.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(uiState.tips) { tip ->
                    TagChip(tip) {
                        viewModel.onQueryChanged(tip)
                        viewModel.search()
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // 结果区
        Column(Modifier.weight(1f)) {
            when {
                uiState.query.isBlank() -> {
                    if (uiState.hotTags.isNotEmpty()) {
                        Text(
                            text = "热门搜索",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                        // 热门搜索：自动换行多行排列（歌手推荐词有 45 个），可纵向滚动
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            uiState.hotTags.forEach { tag ->
                                TagChip(tag) {
                                    viewModel.onQueryChanged(tag)
                                    viewModel.search()
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "输入关键词搜索",
                                fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
                uiState.isSearching -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("搜索中...", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    }
                }
                uiState.error != null -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("搜索失败：${uiState.error}", fontSize = 16.sp, color = MaterialTheme.colorScheme.error)
                    }
                }
                uiState.hasSearched && !hasResults(uiState) -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val countText = when (uiState.type) {
                            SearchType.SONG -> "${uiState.songResults.size} 首"
                            SearchType.SINGER -> "${uiState.singerResults.size} 位"
                            SearchType.ALBUM -> "${uiState.albumResults.size} 张"
                            SearchType.PLAYLIST -> "${uiState.playlistResults.size} 个"
                        }
                        Text("未找到匹配结果 (${countText})", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                    }
                }
                else -> when (uiState.type) {
                    SearchType.SONG -> SongResultList(
                        songs = uiState.songResults,
                        listState = listState,
                        onSongClick = { onSongClick(uiState.songResults, it) },
                        onAddToPlaylist = { music -> addToPlaylistViewModel.show(music) }
                    )
                    SearchType.SINGER -> SingerResultGrid(
                        artists = uiState.singerResults,
                        source = uiState.source,
                        listState = listState,
                        restorer = restorer,
                        onArtistClick = onArtistClick
                    )
                    SearchType.ALBUM -> AlbumResultGrid(
                        albums = uiState.albumResults,
                        source = uiState.source,
                        listState = listState,
                        restorer = restorer,
                        onAlbumClick = onAlbumClick
                    )
                    SearchType.PLAYLIST -> PlaylistResultGrid(
                        playlists = uiState.playlistResults,
                        listState = listState,
                        restorer = restorer,
                        onPlaylistClick = onPlaylistClick
                    )
                }
            }
        }

    }

    if (showKeyboard) {
        // 全屏遮罩：点击非键盘区域关闭自定义键盘；返回键直接关闭（避免焦点/返回栈抢用导致需多次按键）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
                        showKeyboard = false
                        true
                    } else false
                }
                .clickable { showKeyboard = false }
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .clickable { }
            ) {
                if (uiState.query.isNotEmpty() && uiState.tips.isNotEmpty()) {
                    Text(
                        text = "联想词",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(uiState.tips) { tip ->
                            TagChip(tip) {
                                viewModel.onQueryChanged(tip)
                                viewModel.search()
                                showKeyboard = false
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                TvKeyboard(
                    firstKeyFocusRequester = keyboardFocus,
                    onKeyPress = { key ->
                        when (key) {
                            "←退格" -> {
                                val current = uiState.query
                                if (current.isNotEmpty()) {
                                    viewModel.onQueryChanged(current.substring(0, current.length - 1))
                                }
                            }
                            "清空" -> viewModel.clearSearch()
                            "确定" -> {
                                showKeyboard = false
                                viewModel.search()
                            }
                            "空格" -> viewModel.onQueryChanged("${uiState.query} ")
                            else -> viewModel.onQueryChanged("${uiState.query}$key")
                        }
                    }
                )
            }
        }
    }
}

    if (showQrDialog) {
        SearchQrDialog(
            url = remoteUrl,
            onDismiss = {
                showQrDialog = false
                viewModel.stopRemoteInput()
            }
        )
    }

    AddToPlaylistHost(viewModel = addToPlaylistViewModel)
}

@Composable
private fun SearchQrDialog(url: String?, onDismiss: () -> Unit) {
    val closeFocus = remember { FocusRequester() }
    var closeFocused by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.5f)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 36.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "扫码搜索",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(16.dp))
            if (url == null) {
                Text(
                    text = "未获取到局域网地址\n请检查电视网络连接",
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            } else {
                val qrBitmap = remember(url) { generateQrBitmap(url) }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .padding(12.dp)
                ) {
                    Image(
                        bitmap = qrBitmap.asImageBitmap(),
                        contentDescription = "扫码搜索",
                        modifier = Modifier.size(200.dp)
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "扫码输入关键字搜索",
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = url,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
                )
            }
            Spacer(Modifier.height(24.dp))
            Text(
                text = "关闭",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = if (closeFocused) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (closeFocused) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                        else Color.Transparent
                    )
                    .then(
                        if (closeFocused) Modifier.border(
                            3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp)
                        ) else Modifier
                    )
                    .focusRequester(closeFocus)
                    .onFocusChanged { closeFocused = it.isFocused }
                    .clickable { onDismiss() }
                    .padding(horizontal = 28.dp, vertical = 10.dp)
            )
        }
    }

    LaunchedEffect(Unit) { runCatching { closeFocus.requestFocus() } }
}

private fun hasResults(uiState: SearchUiState): Boolean = when (uiState.type) {
    SearchType.SONG -> uiState.songResults.isNotEmpty()
    SearchType.SINGER -> uiState.singerResults.isNotEmpty()
    SearchType.ALBUM -> uiState.albumResults.isNotEmpty()
    SearchType.PLAYLIST -> uiState.playlistResults.isNotEmpty()
}

@Composable
private fun SongResultList(
    songs: List<MusicInfo>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onSongClick: (Int) -> Unit,
    onAddToPlaylist: (MusicInfo) -> Unit = {}
) {
    if (songs.isEmpty()) return
    Text(
        text = "共 ${songs.size} 首",
        fontSize = 14.sp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
        modifier = Modifier.padding(bottom = 8.dp)
    )
    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = PaddingValues(vertical = 6.dp)
    ) {
        itemsIndexed(songs) { index, music ->
            SongListItem(
                music = music,
                mvQueueSongs = songs,
                index = index,
                onClick = { onSongClick(index) },
                onAddToPlaylist = { onAddToPlaylist(music) },
                showAlbumInSubtitle = false
            )
        }
    }
}

@Composable
private fun SingerResultGrid(
    artists: List<SearchArtistItem>,
    source: String,
    listState: androidx.compose.foundation.lazy.LazyListState,
    restorer: ScreenFocusRestorer,
    onArtistClick: (SearchArtistItem, String) -> Unit
) {
    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Text(
                text = "共 ${artists.size} 位",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                modifier = Modifier.padding(top = 4.dp, bottom = 10.dp, start = 16.dp)
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp)
            ) {
                items(artists.size) { index ->
                    val artist = artists[index]
                    val pk = "artist:${artist.id ?: ""}:$source"
                    ArtistCard(
                        artist = artist,
                        onClick = {
                            restorer.record(pk)
                            onArtistClick(artist, source)
                        },
                        modifier = Modifier
                            .width(140.dp)
                            .restorableFocus(restorer, pk)
                    )
                }
            }
        }
    }
}

@Composable
private fun AlbumResultGrid(
    albums: List<AlbumItem>,
    source: String,
    listState: androidx.compose.foundation.lazy.LazyListState,
    restorer: ScreenFocusRestorer,
    onAlbumClick: (AlbumItem, String) -> Unit
) {
    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Text(
                text = "共 ${albums.size} 张",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                modifier = Modifier.padding(top = 4.dp, bottom = 10.dp, start = 16.dp)
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp)
            ) {
                items(albums.size) { index ->
                    val album = albums[index]
                    val pk = "album:${album.id ?: ""}:$source"
                    AlbumCard(
                        album = album,
                        onClick = {
                            restorer.record(pk)
                            onAlbumClick(album, source)
                        },
                        modifier = Modifier
                            .width(140.dp)
                            .restorableFocus(restorer, pk)
                    )
                }
            }
        }
    }
}


@Composable
private fun FilterChip(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val bg = when {
        isSelected -> MaterialTheme.colorScheme.primary
        isFocused -> MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = when {
        isSelected -> MaterialTheme.colorScheme.onPrimary
        isFocused -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .then(
                if (isFocused) Modifier.border(
                    3.dp,
                    if (isSelected) SelectedFocusBorder else MaterialTheme.colorScheme.primary,
                    RoundedCornerShape(14.dp)
                ) else Modifier
            )
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = fg,
                modifier = Modifier
                    .size(16.dp)
                    .padding(end = 4.dp)
            )
        }
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = if (isSelected || isFocused) FontWeight.Bold else FontWeight.Normal,
            color = fg
        )
    }
}

@Composable
private fun TagChip(tag: String, onClick: () -> Unit) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.1f else 1.0f,
        animationSpec = tween(120),
        label = "tagChipScale"
    )
    Text(
        text = tag,
        fontSize = 14.sp,
        fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Normal,
        color = if (isFocused) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
        modifier = Modifier
            .scale(scale)
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (isFocused) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            )
            .then(
                if (isFocused) Modifier.border(
                    3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)
                ) else Modifier
            )
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
private fun ArtistCard(
    artist: SearchArtistItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.05f else 1.0f,
        animationSpec = tween(150),
        label = "artistCardScale"
    )
    Column(
        modifier = modifier
            .scale(scale)
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (isFocused) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
            )
            .then(
                if (isFocused) Modifier.border(
                    3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)
                ) else Modifier
            )
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .aspectRatio(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            CoverImage(
                url = artist.picUrl,
                contentDescription = artist.name,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = artist.name ?: "",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
private fun AlbumCard(
    album: AlbumItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.05f else 1.0f,
        animationSpec = tween(150),
        label = "albumCardScale"
    )
    Column(
        modifier = modifier
            .scale(scale)
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (isFocused) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
            )
            .then(
                if (isFocused) Modifier.border(
                    3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)
                ) else Modifier
            )
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .aspectRatio(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            CoverImage(
                url = album.coverUrl,
                contentDescription = album.name,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = album.name ?: "",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
private fun PlaylistResultGrid(
    playlists: List<Playlist>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    restorer: ScreenFocusRestorer,
    onPlaylistClick: (Playlist) -> Unit
) {
    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Text(
                text = "共 ${playlists.size} 个",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                modifier = Modifier.padding(top = 4.dp, bottom = 10.dp, start = 16.dp)
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp)
            ) {
                items(playlists.size) { index ->
                    val playlist = playlists[index]
                    val pk = "playlist:${playlist.id ?: ""}:${playlist.source ?: ""}"
                    PlaylistCard(
                        playlist = playlist,
                        onClick = {
                            restorer.record(pk)
                            onPlaylistClick(playlist)
                        },
                        modifier = Modifier
                            .width(140.dp)
                            .restorableFocus(restorer, pk)
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistCard(
    playlist: Playlist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.05f else 1.0f,
        animationSpec = tween(150),
        label = "playlistCardScale"
    )
    Column(
        modifier = modifier
            .scale(scale)
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (isFocused) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
            )
            .then(
                if (isFocused) Modifier.border(
                    3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)
                ) else Modifier
            )
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .aspectRatio(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            PlaylistCover(
                playlist = playlist,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = playlist.name ?: "",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}
