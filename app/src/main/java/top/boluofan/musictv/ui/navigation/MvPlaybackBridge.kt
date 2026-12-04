package top.boluofan.musictv.ui.navigation

import androidx.compose.runtime.staticCompositionLocalOf
import top.boluofan.musictv.data.model.MusicInfo
import top.boluofan.musictv.data.model.MvCheckResult

data class MvQueueEntry(val music: MusicInfo, val mv: MvCheckResult)

typealias MvPlaybackAction = (List<MvQueueEntry>, Int) -> Unit

val LocalMvQueueSongs = staticCompositionLocalOf<List<MusicInfo>> { emptyList() }

val LocalMvPlaybackBridge = staticCompositionLocalOf<MvPlaybackAction?> { null }

/** MV 相关入口统一由 LXServer 版本能力检测控制。 */
val LocalMvFeatureEnabled = androidx.compose.runtime.staticCompositionLocalOf { false }
