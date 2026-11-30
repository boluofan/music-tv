package top.boluofan.musictv.ui.search

import top.boluofan.musictv.ui.components.ScanPageHtml

import fi.iki.elonen.NanoHTTPD
import java.util.HashMap

/**
 * 局域网 Web 服务：手机扫码打开搜索页，输入关键词后提交（POST /search），
 * 回传电视端触发搜索，可反复提交。
 */
class SearchWebServer(
    port: Int,
    private val onSearch: (query: String) -> Unit
) : NanoHTTPD(port) {

    override fun serve(session: IHTTPSession): Response {
        if (session.method == Method.POST && session.uri == "/search") {
            session.parseBody(HashMap())
            val query = session.parameters["query"]?.firstOrNull()?.trim().orEmpty()
            return if (query.isBlank()) {
                html(Response.Status.BAD_REQUEST, resultPage("搜索失败", "请输入关键词。"))
            } else {
                onSearch(query)
                html(Response.Status.OK, resultPage("已提交", "电视端正在搜索：$query"))
            }
        }
        return html(Response.Status.OK, PAGE)
    }

    private fun html(status: Response.Status, content: String): Response =
        newFixedLengthResponse(status, "text/html; charset=utf-8", content)

    private fun escapeHtml(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    private fun resultPage(title: String, message: String) =
        ScanPageHtml.resultPage(title, message, "返回搜索页")

    companion object {
        private val PAGE = ScanPageHtml.page("菠萝音乐 · 扫码搜索", """
            <main>
            <header><h1>菠萝音乐</h1><p>扫码搜索 · 手机输入，电视同步</p></header>
            <form method="post" action="/search">
              <h2>搜索关键词</h2>
              <div class="list">
                <label class="field"><span class="name">关键词</span><input name="query" type="text" placeholder="歌曲 / 歌手 / 专辑" autocomplete="off" required></label>
              </div>
              <p class="foot">输入后点下方按钮，电视端会立即开始搜索，可反复提交。</p>
              <button class="btn" type="submit">发送到电视搜索</button>
            </form>
            </main>
            
        """.trimIndent())
    }
}
