package top.boluofan.musictv.ui.settings

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import top.boluofan.musictv.data.api.ApiClient
import top.boluofan.musictv.data.storage.PreferencesDataStore
import top.boluofan.musictv.ui.config.ConfigWebServer
import top.boluofan.musictv.ui.mv.MvServerCompatibility
import top.boluofan.musictv.domain.KeyMapping
import top.boluofan.musictv.domain.MappingTarget
import top.boluofan.musictv.domain.PlayerController
import top.boluofan.musictv.util.LogStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

data class SettingsUiState(
    val themeMode: Int = 0,
    val themeColor: String = "indigo",
    val serverUrl: String = "",
    val mvSupported: Boolean = false,
    val mvServerVersion: String = "",
    val mvChecking: Boolean = false,
    val audioQuality: String = "320k",
    val backgroundPlayback: Boolean = true,
    val autoResumeOnLaunch: Boolean = false,
    val autoOpenPlayerOnLaunch: Boolean = false,
    val playerControlsPersistent: Boolean = false,
    val screensaverTimeoutMinutes: Int = 0,
    val sleepTimerMinutes: Int = 0,
    val sleepTimerRemaining: Int = 0,
    val sleepAfterSongs: Int = 0,
    val sleepAfterSongsRemaining: Int = 0,
    val logExportStatus: String = "",
    val keyMapping: KeyMapping = KeyMapping(),
    val eqEnabled: Boolean = false,
    val sfxEnabled: Boolean = false,
    val soundUnsupportedNotice: Boolean = false,
    // 全局字体缩放（0=小, 1=中, 2=大, 3=特大）
    val fontSizeScale: Int = 1,
    // 歌词字号（sp），范围 20~48，默认 30
    val lyricFontSize: Int = 30,
    // 输入键盘模式（true = 系统键盘，false = 内置遥控器屏幕键盘）
    val useSystemKeyboard: Boolean = false,
    // 崩溃日志
    val crashLogFileNames: List<String> = emptyList(),
    val crashDialogContent: String = "",
    val crashLogStatus: String = ""
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dataStore: PreferencesDataStore,
    private val playerController: PlayerController
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            dataStore.themeMode.collect { mode ->
                _uiState.value = _uiState.value.copy(themeMode = mode)
            }
        }
        viewModelScope.launch {
            dataStore.themeColor.collect { name ->
                _uiState.value = _uiState.value.copy(themeColor = name)
            }
        }
        viewModelScope.launch {
            dataStore.serverUrl.collect { url ->
                _uiState.value = _uiState.value.copy(serverUrl = url ?: "")
            }
        }
        viewModelScope.launch {
            dataStore.mvSupported.collect { supported ->
                _uiState.update { it.copy(mvSupported = supported) }
            }
        }
        viewModelScope.launch {
            dataStore.mvServerVersion.collect { version ->
                _uiState.update { it.copy(mvServerVersion = version) }
            }
        }
        viewModelScope.launch {
            dataStore.quality.collect { q ->
                _uiState.value = _uiState.value.copy(audioQuality = q)
            }
        }
        viewModelScope.launch {
            dataStore.backgroundPlay.collect { enabled ->
                _uiState.value = _uiState.value.copy(backgroundPlayback = enabled)
            }
        }
        viewModelScope.launch {
            dataStore.autoResumeOnLaunch.collect { enabled ->
                _uiState.value = _uiState.value.copy(autoResumeOnLaunch = enabled)
            }
        }
        viewModelScope.launch {
            dataStore.autoOpenPlayerOnLaunch.collect { enabled ->
                _uiState.value = _uiState.value.copy(autoOpenPlayerOnLaunch = enabled)
            }
        }
        viewModelScope.launch {
            dataStore.playerControlsPersistent.collect { enabled ->
                _uiState.value = _uiState.value.copy(playerControlsPersistent = enabled)
            }
        }
        viewModelScope.launch {
            dataStore.screensaverTimeoutMinutes.collect { minutes ->
                _uiState.value = _uiState.value.copy(screensaverTimeoutMinutes = minutes)
            }
        }
        viewModelScope.launch {
            dataStore.keyMapping.collect { mapping ->
                _uiState.value = _uiState.value.copy(keyMapping = mapping)
            }
        }
        viewModelScope.launch {
            dataStore.fontSizeScale.collect { scale ->
                _uiState.value = _uiState.value.copy(fontSizeScale = scale)
            }
        }
        viewModelScope.launch {
            dataStore.lyricFontSize.collect { size ->
                _uiState.value = _uiState.value.copy(lyricFontSize = size)
            }
        }
        viewModelScope.launch {
            dataStore.useSystemKeyboard.collect { enabled ->
                _uiState.value = _uiState.value.copy(useSystemKeyboard = enabled)
            }
        }
        viewModelScope.launch {
            playerController.state.collect { s ->
                _uiState.value = _uiState.value.copy(
                    sleepTimerMinutes = s.sleepTimerMinutes,
                    sleepTimerRemaining = s.sleepTimerRemaining,
                    sleepAfterSongs = s.sleepAfterSongs,
                    sleepAfterSongsRemaining = s.sleepAfterSongsRemaining,
                    eqEnabled = s.eqEnabled,
                    sfxEnabled = s.sfxEnabled
                )
            }
        }
    }

    fun checkMvSupport() {
        if (_uiState.value.mvChecking) return
        _uiState.update { it.copy(mvChecking = true) }
        viewModelScope.launch {
            MvServerCompatibility.refresh(dataStore, force = true)
            _uiState.update { it.copy(mvChecking = false) }
        }
    }

    fun setSleepTimer(minutes: Int) {
        playerController.setSleepTimer(minutes)
    }

    fun setSleepAfterSongs(count: Int) {
        playerController.setSleepAfterSongs(count)
    }

    fun setThemeMode(mode: Int) {
        viewModelScope.launch { dataStore.setThemeMode(mode) }
    }

    fun setThemeColor(name: String) {
        viewModelScope.launch { dataStore.setThemeColor(name) }
    }

    fun setAudioQuality(quality: String) {
        viewModelScope.launch { dataStore.setQuality(quality) }
    }

    fun setBackgroundPlayback(enabled: Boolean) {
        viewModelScope.launch { dataStore.setBackgroundPlay(enabled) }
    }

    fun setAutoResumeOnLaunch(enabled: Boolean) {
        viewModelScope.launch { dataStore.setAutoResumeOnLaunch(enabled) }
    }

    fun setAutoOpenPlayerOnLaunch(enabled: Boolean) {
        viewModelScope.launch { dataStore.setAutoOpenPlayerOnLaunch(enabled) }
    }

    fun setPlayerControlsPersistent(enabled: Boolean) {
        viewModelScope.launch { dataStore.setPlayerControlsPersistent(enabled) }
    }

    fun setScreensaverTimeoutMinutes(minutes: Int) {
        viewModelScope.launch { dataStore.setScreensaverTimeoutMinutes(minutes) }
    }

    fun setFontSizeScale(scale: Int) {
        viewModelScope.launch { dataStore.setFontSizeScale(scale) }
    }

    fun setLyricFontSize(size: Int) {
        viewModelScope.launch { dataStore.setLyricFontSize(size) }
    }

    fun setUseSystemKeyboard(enabled: Boolean) {
        viewModelScope.launch { dataStore.setUseSystemKeyboard(enabled) }
    }

    // 音效总开关：开启时分别校验设备能力，均衡器与音效任一支持即可；都不支持则提示
    fun setSoundEnabled(enabled: Boolean) {
        if (!enabled) {
            playerController.setEqualizerEnabled(false)
            playerController.setSfxEnabled(false)
            return
        }
        var pending = 2
        var anySupported = false
        playerController.setEqualizerEnabled(true) { ok ->
            if (ok) anySupported = true
            if (--pending == 0 && !anySupported) {
                _uiState.value = _uiState.value.copy(soundUnsupportedNotice = true)
            }
        }
        playerController.setSfxEnabled(true) { ok ->
            if (ok) anySupported = true
            if (--pending == 0 && !anySupported) {
                _uiState.value = _uiState.value.copy(soundUnsupportedNotice = true)
            }
        }
    }

    fun dismissSoundUnsupportedNotice() {
        _uiState.value = _uiState.value.copy(soundUnsupportedNotice = false)
    }

    fun setKeyMapping(target: MappingTarget, keyCode: Int) {
        viewModelScope.launch {
            val current = _uiState.value.keyMapping
            dataStore.setKeyMapping(
                when (target) {
                    MappingTarget.UP -> current.copy(up = keyCode)
                    MappingTarget.DOWN -> current.copy(down = keyCode)
                    MappingTarget.LEFT -> current.copy(left = keyCode)
                    MappingTarget.RIGHT -> current.copy(right = keyCode)
                    MappingTarget.BACK -> current.copy(back = keyCode)
                    MappingTarget.CONFIRM -> current.copy(confirm = keyCode)
                    MappingTarget.TOP -> current.copy(top = keyCode)
                    MappingTarget.BOTTOM -> current.copy(bottom = keyCode)
                    MappingTarget.ACCOMPANIMENT -> current.copy(accompaniment = keyCode)
                }
            )
        }
    }

    fun resetKeyMapping() {
        viewModelScope.launch { dataStore.setKeyMapping(KeyMapping()) }
    }

    // 重启应用：先发启动 Intent 再退出进程，由系统重新拉起
    fun restartApp() {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(intent)
        Runtime.getRuntime().exit(0)
    }

    /** 清除全部认证数据（设置页「清除配置」） */
    fun clearAllAuth() {
        viewModelScope.launch {
            dataStore.clearAllAuth()
            ApiClient.authInterceptor.username = null
            ApiClient.authInterceptor.token = null
        }
    }

    fun exportLogs() {
        _uiState.value = _uiState.value.copy(logExportStatus = "正在导出…")
        viewModelScope.launch(Dispatchers.IO) {
            val status = runCatching {
                val fileName = "music-tv-log-" +
                    SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + ".txt"
                val process = Runtime.getRuntime()
                    .exec(arrayOf("logcat", "-d", "-v", "threadtime"))
                val file = File(LogStore.dir(context), fileName)
                process.inputStream.bufferedReader().use { reader ->
                    file.bufferedWriter().use { writer ->
                        reader.forEachLine { writer.appendLine(sanitizeLogLine(it)) }
                    }
                }
                startLogServer(file)
                if (_logDownloadUrl.value != null) "已导出 $fileName（已脱敏），手机扫码即可下载"
                else "已导出 $fileName（已脱敏），未获取到局域网地址，无法扫码下载"
            }.getOrElse { e -> "导出失败：${e.message}" }
            _uiState.value = _uiState.value.copy(logExportStatus = status)
        }
    }

    private var logServer: LogDownloadServer? = null

    private val _logDownloadUrl = MutableStateFlow<String?>(null)
    val logDownloadUrl: StateFlow<String?> = _logDownloadUrl.asStateFlow()

    private fun startLogServer(file: File) {
        logServer?.stop()
        logServer = null
        _logDownloadUrl.value = null
        val ip = ConfigWebServer.localIpAddress() ?: return
        for (port in LOG_PORTS) {
            val server = LogDownloadServer(port, file)
            if (runCatching { server.start() }.isSuccess) {
                logServer = server
                _logDownloadUrl.value = "http://$ip:$port"
                return
            }
        }
    }

    fun stopLogDownload() {
        logServer?.stop()
        logServer = null
        _logDownloadUrl.value = null
    }

    override fun onCleared() {
        stopLogDownload()
    }

    private fun sanitizeLogLine(line: String): String {
        var s = line
        // HTTP 头：Authorization / Cookie / Set-Cookie
        s = s.replace(SENSITIVE_HEADER_REGEX, "$1: ***")
        // JSON 字段：token / password / secret 等
        s = s.replace(SENSITIVE_JSON_REGEX, "$1***$2")
        // URL 参数或 key=value 形式的 token / password
        s = s.replace(SENSITIVE_PARAM_REGEX, "$1***")
        // 裸 JWT
        s = s.replace(JWT_REGEX, "***.***.***")
        return s
    }

    // === 崩溃日志功能 ===

    fun openCrashLogDialog() {
        val files = CrashReporter.getRecentCrashes(context)
        val fileNames = files.map { it.name }
        _uiState.update { it.copy(crashLogFileNames = fileNames) }
        if (files.isNotEmpty()) {
            val content = CrashReporter.loadCrashContent(files[0]) ?: ""
            _uiState.update { it.copy(crashDialogContent = sanitizeCrashContent(content)) }
        } else {
            _uiState.update { it.copy(crashDialogContent = "暂无崩溃日志") }
        }
    }

    fun selectCrashLog(index: Int) {
        val files = CrashReporter.getRecentCrashes(context)
        if (index in files.indices) {
            val content = CrashReporter.loadCrashContent(files[index]) ?: ""
            _uiState.update { it.copy(crashDialogContent = sanitizeCrashContent(content)) }
        }
    }

    fun exportLatestCrash() {
        val files = CrashReporter.getRecentCrashes(context)
        if (files.isEmpty()) {
            _uiState.update { it.copy(crashLogStatus = "暂无崩溃日志") }
            return
        }
        val content = CrashReporter.loadCrashContent(files[0]) ?: ""
        val intent = CrashReporter.createShareIntent(context, sanitizeCrashContent(content), files[0].name)
        if (intent != null) {
            context.startActivity(Intent.createChooser(intent, "分享崩溃日志"))
            _uiState.update { it.copy(crashLogStatus = "正在分享...") }
        } else {
            _uiState.update { it.copy(crashLogStatus = "导出失败") }
        }
    }

    fun copyLatestCrash() {
        val files = CrashReporter.getRecentCrashes(context)
        if (files.isEmpty()) {
            _uiState.update { it.copy(crashLogStatus = "暂无崩溃日志") }
            return
        }
        val content = CrashReporter.loadCrashContent(files[0]) ?: ""
        CrashReporter.copyToClipboard(context, sanitizeCrashContent(content))
        _uiState.update { it.copy(crashLogStatus = "已复制到剪贴板") }
    }

    fun clearAllCrashLogs() {
        val count = CrashReporter.clearCrashes(context)
        _uiState.update {
            it.copy(
                crashLogStatus = "已删除 $count 条崩溃日志",
                crashDialogContent = "",
                crashLogFileNames = emptyList()
            )
        }
    }

    fun dismissCrashStatus() {
        _uiState.value = _uiState.value.copy(crashLogStatus = "")
    }

    private fun sanitizeCrashContent(content: String): String {
        var s = content
        s = s.replace(SENSITIVE_HEADER_REGEX, "$1: ***")
        s = s.replace(SENSITIVE_JSON_REGEX, "$1***$2")
        s = s.replace(SENSITIVE_PARAM_REGEX, "$1***")
        s = s.replace(JWT_REGEX, "***.***.***")
        return s
    }

    private companion object {
        val LOG_PORTS = intArrayOf(18907, 18908, 18909)
        val SENSITIVE_HEADER_REGEX =
            Regex("(?i)\\b(authorization|cookie|set-cookie|x-api-key)\\s*:\\s*.*")
        val SENSITIVE_JSON_REGEX =
            Regex("(?i)(\"(?:access_token|refresh_token|token|password|secret)\"\\s*:\\s*\")[^\"]*(\")")
        val SENSITIVE_PARAM_REGEX =
            Regex("(?i)\\b((?:access_token|refresh_token|token|password|secret)=)[^&\\s\"']+")
        val JWT_REGEX =
            Regex("\\beyJ[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}\\b")
    }
}
