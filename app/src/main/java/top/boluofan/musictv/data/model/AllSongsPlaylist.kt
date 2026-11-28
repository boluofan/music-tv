package top.boluofan.musictv.data.model

/**
 * 「全部曲库」虚拟歌单：把用户曲库内所有歌曲当作一个歌单，客户端固定置顶展示。
 * id 用字符串常量，避开 default/love 与服务端歌单 id。
 */
object AllSongsPlaylist {
    const val ID = "__all_songs__"
    const val NAME = "全部曲库"
    const val DESC = "曲库内全部歌曲，自动同步新增"

    fun isAllSongs(id: String?) = id == ID

    /** 副标题三态：统计中 / 加载中带增量 / 完成 */
    fun subtitle(count: Int, isLoading: Boolean): String = when {
        count == 0 -> if (isLoading) "仅歌曲 · 统计中…" else "仅歌曲 0 首"
        isLoading -> "仅歌曲 $count+ 首"
        else -> "仅歌曲 $count 首"
    }

    fun playlist(songs: List<MusicInfo>): Playlist = Playlist(
        id = ID,
        name = NAME,
        desc = DESC,
        songs = songs
    )
}
