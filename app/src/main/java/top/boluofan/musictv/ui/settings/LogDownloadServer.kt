package top.boluofan.musictv.ui.settings

import top.boluofan.musictv.ui.components.ScanPageHtml

import fi.iki.elonen.NanoHTTPD
import java.io.File
import java.io.FileInputStream

/** 局域网 Web 服务：手机扫码打开下载页，下载电视端导出的日志文件 */
class LogDownloadServer(port: Int, private val file: File) : NanoHTTPD(port) {

    override fun serve(session: IHTTPSession): Response {
        if (session.method == Method.GET && session.uri == "/download") {
            if (!file.isFile) return text(Response.Status.NOT_FOUND, "文件不存在。")
            val response = newFixedLengthResponse(
                Response.Status.OK, "text/plain; charset=utf-8", FileInputStream(file), file.length()
            )
            response.addHeader("Content-Disposition", "attachment; filename=\"${file.name}\"")
            return response
        }
        return html(Response.Status.OK, PAGE.replace("{{name}}", escapeHtml(file.name)))
    }

    private fun html(status: Response.Status, content: String): Response =
        newFixedLengthResponse(status, "text/html; charset=utf-8", content)

    private fun text(status: Response.Status, content: String): Response =
        newFixedLengthResponse(status, "text/plain; charset=utf-8", content)

    private fun escapeHtml(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    companion object {
        private val PAGE = ScanPageHtml.page("菠萝音乐 · 日志下载", """
            <div class="center"><div class="card">
              <h2>菠萝音乐</h2>
              <p class="name">{{name}}</p>
              <a class="btn" href="/download" download>下载日志文件</a>
            </div></div>
            
        """.trimIndent())
    }
}
