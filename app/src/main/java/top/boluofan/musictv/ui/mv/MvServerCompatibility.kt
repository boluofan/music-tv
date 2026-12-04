package top.boluofan.musictv.ui.mv

import kotlinx.coroutines.flow.first
import top.boluofan.musictv.data.api.ApiClient
import top.boluofan.musictv.data.storage.PreferencesDataStore

/** 通过 LXServer 前端配置版本判断 MV API 是否可用。 */
object MvServerCompatibility {
    private const val MINIMUM_MV_VERSION = "2.2.1"

    suspend fun refresh(dataStore: PreferencesDataStore, force: Boolean = false): Boolean {
        val serverUrl = dataStore.serverUrl.first().orEmpty()
        if (serverUrl.isBlank()) {
            dataStore.clearMvServerCapability()
            MvAvailabilityRepository.setEnabled(false)
            return false
        }
        if (!force && dataStore.mvCapabilityChecked.first() &&
            dataStore.mvCheckedServerUrl.first() == serverUrl
        ) {
            val cached = dataStore.mvSupported.first()
            MvAvailabilityRepository.setEnabled(cached)
            return cached
        }
        val version = runCatching { ApiClient.getServerVersion() }.getOrNull()
        val supported = version?.let(::isAtLeastMvVersion) ?: false
        dataStore.setMvServerCapability(supported, version.orEmpty(), serverUrl)
        MvAvailabilityRepository.setEnabled(supported)
        return supported
    }

    internal fun isAtLeastMvVersion(version: String): Boolean {
        val normalized = version.substringBefore('+')
        val isPrerelease = normalized.contains('-')
        val numbers = Regex("\\d+").findAll(normalized.substringBefore('-'))
            .mapNotNull { it.value.toIntOrNull() }
            .toList()
        if (numbers.isEmpty()) return false

        val required = MINIMUM_MV_VERSION.split('.').map { it.toInt() }
        for (index in 0 until maxOf(numbers.size, required.size)) {
            val actual = numbers.getOrElse(index) { 0 }
            val minimum = required.getOrElse(index) { 0 }
            if (actual != minimum) return actual > minimum
        }
        // 2.2.1-beta 低于正式版 2.2.1。
        return !isPrerelease
    }
}
