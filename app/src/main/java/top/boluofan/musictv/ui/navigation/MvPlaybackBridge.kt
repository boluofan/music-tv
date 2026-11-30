package top.boluofan.musictv.ui.navigation

import androidx.compose.runtime.staticCompositionLocalOf
import top.boluofan.musictv.data.model.MusicInfo
import top.boluofan.musictv.data.model.MvCheckResult

typealias MvPlaybackAction = (MusicInfo, MvCheckResult) -> Unit

val LocalMvPlaybackBridge = staticCompositionLocalOf<MvPlaybackAction?> { null }
