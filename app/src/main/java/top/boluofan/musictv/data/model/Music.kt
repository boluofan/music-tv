package top.boluofan.musictv.data.model

import com.google.gson.annotations.SerializedName

data class MusicInfo(
    @SerializedName("id") val id: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("singer") val singer: String? = null,
    @SerializedName("source") val source: String? = null,
    @SerializedName("interval") val interval: String? = null,
    @SerializedName("img") val img: String? = null,
    @SerializedName("albumId") val albumId: String? = null,
    @SerializedName("albumName") val albumName: String? = null,
    @SerializedName(value = "songmid", alternate = ["musicId"]) val songmid: String? = null,
    @SerializedName("hash") val hash: String? = null,
    @SerializedName("copyrightId") val copyrightId: String? = null,
    @SerializedName("types") val types: List<QualityInfo>? = null,
    @SerializedName("meta") val meta: MusicMeta? = null,
    @SerializedName("hasMv") val hasMv: Boolean? = null,
    @SerializedName("mvId") val mvId: String? = null,
    @SerializedName("mvList") val mvList: List<MvCheckMvItem>? = null
) {
    val picUrl: String?
        get() = img ?: meta?.picUrl

    val songId: String
        get() {
            if (!songmid.isNullOrEmpty()) return songmid
            meta?.songId?.let {
                return it.toString().toBigDecimalOrNull()?.toPlainString() ?: it.toString()
            }
            return id.orEmpty()
        }

    /**
     * 歌单条目的稳定 id。lxserver 的 listMusicAdd / listMusicRemove 均以 item.id 去重与匹配，
     * 缺 id 的歌曲会被静默丢弃（接口仍返回 200）。优先沿用服务端已有 id 以兼容老数据，
     * 否则按 LX Music 约定生成 source_songId。
     */
    val listId: String
        get() = id?.takeIf { it.isNotBlank() } ?: "${source.orEmpty()}_${songId}"

    val qualityTypes: List<QualityInfo>?
        get() = types ?: meta?.qualitys
}

data class MusicMeta(
    @SerializedName("songId") val songId: Any? = null,
    @SerializedName("picUrl") val picUrl: String? = null,
    @SerializedName("albumName") val albumName: String? = null,
    @SerializedName("qualitys") val qualitys: List<QualityInfo>? = null
)

data class QualityInfo(
    @SerializedName("type") val type: String? = null,
    @SerializedName("size") val size: String? = null
)

data class MusicUrlResponse(
    @SerializedName("url") val url: String? = null,
    @SerializedName("type") val type: String? = null,
    @SerializedName("sourceName") val sourceName: String? = null,
    @SerializedName("attempts") val attempts: List<Map<String, Any?>>? = null,
    @SerializedName("requestedSource") val requestedSource: String? = null,
    @SerializedName("downloadSource") val downloadSource: String? = null
) {
    val isValid: Boolean get() = !url.isNullOrEmpty()
}

data class LyricInfo(
    @SerializedName("lyric") val lyric: String? = null,
    @SerializedName("tlyric") val tlyric: String? = null,
    @SerializedName("rlyric") val rlyric: String? = null,
    @SerializedName("lxlyric") val lxlyric: String? = null
) {
    val hasLyric: Boolean get() = !lyric.isNullOrEmpty()
    val hasTlyric: Boolean get() = !tlyric.isNullOrEmpty()
    val hasLxlyric: Boolean get() = !lxlyric.isNullOrEmpty()
}


data class MvCheckRequest(
    @SerializedName("songs") val songs: List<MvCheckInput>
)

data class MvCheckInput(
    @SerializedName("key") val key: String,
    @SerializedName("source") val source: String,
    @SerializedName("songmid") val songmid: String,
    @SerializedName("name") val name: String = "",
    @SerializedName("singer") val singer: String = "",
    @SerializedName("mvId") val mvId: String? = null,
    @SerializedName("hasMv") val hasMv: Boolean? = null
)

data class MvCheckResponse(
    @SerializedName("result") val result: Map<String, MvCheckResult>? = null
)

data class MvCheckResult(
    @SerializedName("hasMv") val hasMv: Boolean = false,
    @SerializedName("mvId") val mvId: String? = null,
    @SerializedName("mvList") val mvList: List<MvCheckMvItem>? = null
)

data class MvCheckMvItem(
    @SerializedName("id") val id: String,
    @SerializedName("copyrightId") val copyrightId: String? = null,
    @SerializedName("name") val name: String? = null
)

/** LXServer /api/music/mv/list 中的歌曲关联 MV 条目。 */
data class SongMvItem(
    @SerializedName("id") val id: String,
    @SerializedName("name") val name: String = "",
    @SerializedName("artist") val artist: String? = null,
    @SerializedName("cover") val cover: String? = null,
    @SerializedName("duration") val duration: Int? = null,
    @SerializedName("source") val source: String,
    @SerializedName("copyrightId") val copyrightId: String? = null,
    @SerializedName("isPrimary") val isPrimary: Boolean = false,
    @SerializedName("tag") val tag: String? = null
)

data class SongMvListResponse(
    @SerializedName("code") val code: Int? = null,
    @SerializedName("list") val list: List<SongMvItem>? = null,
    @SerializedName("error") val error: String? = null
)

/** LXServer /api/music/mv/url 返回的完整播放详情。 */
data class MvPlayDetail(
    @SerializedName("id") val id: String,
    @SerializedName("name") val name: String = "",
    @SerializedName("artist") val artist: String? = null,
    @SerializedName("cover") val cover: String? = null,
    @SerializedName("url") val url: String,
    @SerializedName("brs") val brs: Map<String, String> = emptyMap(),
    @SerializedName("streamType") val streamType: String = "mp4",
    @SerializedName("source") val source: String
)

data class MvPlayResponse(
    @SerializedName("code") val code: Int? = null,
    @SerializedName("detail") val detail: MvPlayDetail? = null,
    @SerializedName("error") val error: String? = null
)

/** LXServer 发现页 mvs 板块数据。 */
data class DiscoverMv(
    @SerializedName("id") val id: String,
    @SerializedName("name") val name: String,
    @SerializedName("artist") val artist: String? = null,
    @SerializedName("img") val img: String? = null,
    @SerializedName("playCount") val playCount: Long? = null,
    @SerializedName("duration") val duration: Int? = null,
    @SerializedName("source") val source: String
)


/** LXServer /api/music/discover/explore?kind=mvs 的分页响应。 */
data class DiscoverMvPageResponse(
    @SerializedName("kind") val kind: String? = null,
    @SerializedName("source") val source: String? = null,
    @SerializedName("area") val area: String? = null,
    @SerializedName("type") val type: String? = null,
    @SerializedName("page") val page: Int = 1,
    @SerializedName("list") val list: List<DiscoverMv>? = null
)
