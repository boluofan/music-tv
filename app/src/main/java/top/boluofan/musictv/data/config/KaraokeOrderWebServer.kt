package top.boluofan.musictv.data.config

import android.util.Log
import com.google.gson.Gson
import fi.iki.elonen.NanoHTTPD
import top.boluofan.musictv.data.model.MusicInfo

/**
 * 扫码点歌服务（K 歌模式专用）：
 * - 手机扫码进入「点歌」页面，可搜索 5 个平台（tx/kw/kg/wy/mg）歌曲并加入 K 歌独立歌单
 * - 端点：/、/order/search、/order/add、/order/top、/order/play、/order/remove、/order/queue
 * - 端口 9089（与 music-tv 现有 ConfigWebServer 8089/9090 错开，启动失败扫描 9080-9099）
 * - 入口点歌：扫码后由 PlayerViewModel 启动；退出 K 歌时停服，二维码随 URL 失效而消失
 *
 * 页面样式与 ConfigWebServer 保持一致（浅色/深色自适应的 iOS 分组列表风格）。
 */
class KaraokeOrderWebServer(
    port: Int,
    private val onOrderSearch: ((keyword: String, source: String) -> List<MusicInfo>)? = null,
    private val onOrderAdd: ((song: MusicInfo) -> Unit)? = null,
    private val onOrderTop: ((index: Int) -> Unit)? = null,
    private val onOrderRemove: ((index: Int) -> Unit)? = null,
    private val onOrderQueue: (() -> List<MusicInfo>)? = null,
    private val onOrderPlay: ((index: Int) -> Unit)? = null,
    private val onOrderCurrentIndex: (() -> Int)? = null
) : NanoHTTPD(port) {

    private val gson = Gson()

    override fun serve(session: IHTTPSession): Response {
        // 当前 K 歌歌单（禁用缓存：手机端 5 秒轮询需实时反映已唱移除/置顶变化）
        if (session.method == Method.GET && session.uri.startsWith("/order/queue")) {
            val queue = onOrderQueue?.invoke().orEmpty()
            val currentIndex = onOrderCurrentIndex?.invoke() ?: -1
            val json = queue.mapIndexed { index, song ->
                """{"index":$index,"current":${index == currentIndex},"title":${esc(song.name)},"artist":${esc(song.singer)},"id":${esc(song.songId)},"source":${esc(song.source)}}"""
            }.joinToString(",", "[", "]")
            return json(Response.Status.OK, json).apply {
                addHeader("Cache-Control", "no-store")
            }
        }
        // 搜索（POST /order/search 接收 keyword + source，返回候选 List<MusicInfo> JSON）
        if (session.method == Method.POST && session.uri == "/order/search") {
            session.parseBody(HashMap())
            val onOrderSearch = onOrderSearch
                ?: return text(Response.Status.BAD_REQUEST, "电视端当前不在 K 歌模式，无法搜索。")
            val keyword = session.parameters["keyword"]?.firstOrNull()?.trim().orEmpty()
            val source = session.parameters["source"]?.firstOrNull()?.trim().orEmpty()
            if (keyword.isBlank()) return text(Response.Status.BAD_REQUEST, "请输入搜索关键字。")
            if (source.isBlank()) return text(Response.Status.BAD_REQUEST, "请选择平台。")
            val results = runCatching { onOrderSearch(keyword, source) }
                .getOrDefault(emptyList())
            return json(Response.Status.OK, gson.toJson(results))
        }
        // 加入 K 歌歌单（POST /order/add 接收 song JSON）
        if (session.method == Method.POST && session.uri == "/order/add") {
            try {
                session.parseBody(HashMap())
            } catch (e: Throwable) {
                Log.e(TAG, "parseBody failed", e)
                return text(Response.Status.INTERNAL_ERROR, "parse error: ${e.message}")
            }
            val onOrderAdd = onOrderAdd
                ?: return text(Response.Status.BAD_REQUEST, "电视端当前不在 K 歌模式，无法点歌。")
            val songJson = session.parameters["song"]?.firstOrNull().orEmpty()
            val song = runCatching { gson.fromJson(songJson, MusicInfo::class.java) }.getOrNull()
                ?: return text(Response.Status.BAD_REQUEST, "歌曲数据无效。")
            try {
                onOrderAdd(song)
            } catch (e: Throwable) {
                Log.e(TAG, "onOrderAdd threw", e)
                return text(Response.Status.INTERNAL_ERROR, "onOrderAdd error: ${e.message}")
            }
            return text(Response.Status.OK, "已点歌：${song.name.orEmpty()}")
        }
        // 置顶（下一首演唱）
        if (session.method == Method.POST && session.uri == "/order/top") {
            val onOrderTop = onOrderTop
                ?: return notInKaraokeMode()
            val index = validQueueIndex(session)
                ?: return invalidIndex()
            onOrderTop(index)
            return text(Response.Status.OK, "已置顶。")
        }
        // 切歌（把目标曲移到当前曲下一位并立即演唱，与电视端「切歌」一致）
        if (session.method == Method.POST && session.uri == "/order/play") {
            val onOrderPlay = onOrderPlay
                ?: return notInKaraokeMode()
            val index = validQueueIndex(session)
                ?: return invalidIndex()
            onOrderPlay(index)
            return text(Response.Status.OK, "已切歌。")
        }
        // 删除（移出 K 歌歌单）
        if (session.method == Method.POST && session.uri == "/order/remove") {
            val onOrderRemove = onOrderRemove
                ?: return notInKaraokeMode()
            val index = validQueueIndex(session)
                ?: return invalidIndex()
            onOrderRemove(index)
            return text(Response.Status.OK, "已删除。")
        }
        return html(Response.Status.OK, PAGE)
    }

    /**
     * 解析并校验队列下标。手机端 5 秒轮询，歌单可能在两次刷新之间被电视端改动，
     * 旧下标必须拒绝，否则会误把别的歌曲置顶/切歌/删除。
     */
    private fun validQueueIndex(session: IHTTPSession): Int? {
        session.parseBody(HashMap())
        val index = session.parameters["index"]?.firstOrNull()?.toIntOrNull() ?: return null
        if (index < 0) return null
        val size = onOrderQueue?.invoke()?.size ?: return index
        return index.takeIf { it < size }
    }

    private fun notInKaraokeMode(): Response =
        text(Response.Status.BAD_REQUEST, "电视端当前不在 K 歌模式。")

    private fun invalidIndex(): Response =
        text(Response.Status.BAD_REQUEST, "无效序号或歌单已变化，请刷新后重试。")

    private fun esc(value: String?): String {
        val s = value.orEmpty()
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
        return "\"$s\""
    }

    private fun html(status: Response.Status, content: String): Response =
        newFixedLengthResponse(status, "text/html; charset=utf-8", content)

    private fun json(status: Response.Status, content: String): Response =
        newFixedLengthResponse(status, "application/json; charset=utf-8", content)

    private fun text(status: Response.Status, content: String): Response =
        newFixedLengthResponse(status, "text/plain; charset=utf-8", content)

    companion object {
        private const val TAG = "KaraokeOrderWebServer"

        // 默认端口；启动失败时由 PlayerViewModel 扫描 9080-9099 找空端口
        const val DEFAULT_PORT = 9089
        const val PORT_SCAN_START = 9080
        const val PORT_SCAN_END = 9099

        // 平台 code → 显示名（与 SourceLabel.kt 保持一致）
        private val SOURCE_NAMES = linkedMapOf(
            "tx" to "小秋",
            "kw" to "小蜗",
            "kg" to "小枸",
            "wy" to "小芸",
            "mg" to "小蜜"
        )

        // 页面样式与 ConfigWebServer 一致：浅色/深色自适应的 iOS 分组列表
        private val PAGE = """
            <!DOCTYPE html><html lang="zh"><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
            <meta name="theme-color" content="#f2f2f7" media="(prefers-color-scheme: light)">
            <meta name="theme-color" content="#000000" media="(prefers-color-scheme: dark)">
            <title>菠萝音乐 · 扫码点歌</title>
            <style>
            :root{--bg:#f2f2f7;--card:#fff;--label:#000;--secondary:rgba(60,60,67,.6);
            --tertiary:rgba(60,60,67,.3);--sep:rgba(60,60,67,.18);--tint:#007aff;
            --fill:rgba(118,118,128,.12);--danger:#ff3b30}
            @media (prefers-color-scheme:dark){:root{--bg:#000;--card:#1c1c1e;--label:#fff;
            --secondary:rgba(235,235,245,.6);--tertiary:rgba(235,235,245,.3);--sep:rgba(84,84,88,.6);
            --tint:#0a84ff;--fill:rgba(118,118,128,.24);--danger:#ff453a}}
            *{box-sizing:border-box;-webkit-tap-highlight-color:transparent}
            html{-webkit-text-size-adjust:100%}
            body{margin:0;background:var(--bg);color:var(--label);
            font:17px/1.35 -apple-system,BlinkMacSystemFont,"SF Pro Text","PingFang SC","HarmonyOS Sans SC",system-ui,sans-serif}
            button,input,select{font:inherit;color:inherit}
            [hidden]{display:none!important}
            main{max-width:720px;margin:0 auto;padding:env(safe-area-inset-top) 16px calc(env(safe-area-inset-bottom) + 32px)}
            header{padding:28px 4px 4px}
            header h1{font-size:34px;font-weight:700;letter-spacing:-.02em;margin:0}
            header p{margin:2px 0 0;color:var(--secondary);font-size:15px}
            h2{font-size:13px;font-weight:400;color:var(--secondary);margin:24px 16px 7px}
            .foot{color:var(--secondary);font-size:13px;margin:7px 16px 0}
            .foot.err{color:var(--danger)}
            .list{background:var(--card);border-radius:12px;overflow:hidden}
            .item{position:relative;display:flex;align-items:center;gap:12px;width:100%;min-height:48px;
            padding:11px 16px;border:0;background:none;text-align:left;text-decoration:none}
            .item+.item::before{content:"";position:absolute;top:0;left:16px;right:0;height:.5px;background:var(--sep)}
            .item .txt{flex:1;min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
            .item .sub{display:block;font-size:13px;color:var(--secondary);margin-top:2px;line-height:1.35;
            overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
            .item .name{flex:none;width:64px;color:var(--label)}
            .field input,.field select{flex:1;min-width:0;font-size:16px;background:none;border:0;outline:none;padding:0}
            .field input::placeholder{color:var(--tertiary)}
            .field select{appearance:none;-webkit-appearance:none;text-align:right;color:var(--tint);font-weight:600}
            .link{appearance:none;border:0;background:none;color:var(--tint);padding:0;cursor:pointer;
            font-size:15px;font-weight:600;white-space:nowrap}
            .link.danger{color:var(--danger)}
            .btn{display:flex;align-items:center;justify-content:center;gap:8px;width:100%;padding:14px;border:0;
            border-radius:12px;background:var(--tint);color:#fff;font-weight:600;text-decoration:none;cursor:pointer;margin-top:12px}
            .btn:active{opacity:.8}
            .actions{display:flex;gap:14px;flex:none}
            @media (hover:hover) and (pointer:fine){label.item:hover{background:var(--fill)}}
            @media (min-width:900px){main{max-width:1000px;padding-left:40px;padding-right:40px}}
            </style></head><body>
            <main>
            <header><h1>菠萝音乐</h1><p>扫码点歌 · 电视端进入 K 歌模式后可点歌</p></header>
            <section>
              <h2>搜索歌曲</h2>
              <div class="list">
                <form id="orderSearchForm">
                  <label class="item field"><span class="name">平台</span>
                    <select id="orderSource" name="source">
                      ${SOURCE_NAMES.entries.joinToString("") { (code, name) ->
                          """<option value="$code">$name（$code）</option>"""
                      }}
                    </select></label>
                  <label class="item field"><span class="name">歌曲</span><input name="keyword" id="orderKeyword" type="text" placeholder="歌曲、歌手或专辑" required></label>
                </form>
              </div>
              <button class="btn" type="submit" form="orderSearchForm">搜索</button>
              <p class="foot" id="orderSearchStatus"></p>
              <div id="orderResults"></div>
            </section>
            <section>
              <h2>当前 K 歌歌单</h2>
              <div class="list" id="orderQueue"><div class="item"><span class="txt">加载中…</span></div></div>
            </section>
            </main>
            <script>
            function escHtml(t){return (t==null?'':String(t)).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;');}
            function setStatus(el,msg,ok){
              el.textContent=msg;
              el.className=ok===undefined?'foot':(ok?'foot':'foot err');
            }
            document.getElementById('orderSearchForm').addEventListener('submit',function(e){
              e.preventDefault();
              var status=document.getElementById('orderSearchStatus');
              var keyword=document.getElementById('orderKeyword').value.trim();
              var source=document.getElementById('orderSource').value;
              if(!keyword){setStatus(status,'请输入搜索关键字',false);return;}
              if(!source){setStatus(status,'请选择平台',false);return;}
              setStatus(status,'搜索中...');
              fetch('/order/search',{method:'POST',
                headers:{'Content-Type':'application/x-www-form-urlencoded'},
                body:'keyword='+encodeURIComponent(keyword)+'&source='+encodeURIComponent(source)})
                .then(function(r){return r.json().then(function(list){
                  if(!Array.isArray(list)){setStatus(status,'搜索失败',false);return;}
                  setStatus(status,'找到 '+list.length+' 首',true);
                  renderOrderResults(list);
                });})
                .catch(function(){setStatus(status,'搜索失败，请确认电视端在 K 歌模式',false);});
            });
            function renderOrderResults(list){
              var el=document.getElementById('orderResults');
              if(!list.length){el.innerHTML='<div class="list"><div class="item"><span class="txt">无结果</span></div></div>';return;}
              el.innerHTML='<div class="list">'+list.map(function(s){
                var json=JSON.stringify(s);
                return '<div class="item"><span class="txt">'+escHtml(s.name||'')+' - '+escHtml(s.singer||'')+
                  '<span class="sub">['+escHtml(s.source||'')+']</span></span>'+
                  '<button class="link" data-order-add="'+escHtml(json)+'">点歌</button></div>';
              }).join('')+'</div>';
              el.querySelectorAll('button[data-order-add]').forEach(function(btn){
                btn.addEventListener('click',function(){orderAdd(btn.getAttribute('data-order-add'));});
              });
            }
            window.orderAdd=function(songJson){
              fetch('/order/add',{method:'POST',
                headers:{'Content-Type':'application/x-www-form-urlencoded'},
                body:'song='+encodeURIComponent(songJson)})
                .then(function(){loadOrder();}).catch(function(){loadOrder();});
            };
            function loadOrder(){
              fetch('/order/queue?t='+Date.now(),{cache:'no-store'}).then(function(r){return r.json();}).then(function(list){
                var el=document.getElementById('orderQueue');
                if(!list.length){el.innerHTML='<div class="item"><span class="txt">队列为空</span></div>';return;}
                el.innerHTML=list.map(function(s){
                  var actions=s.current
                    ? '<span class="link">演唱中</span>'
                    : '<span class="actions"><button class="link" data-act="top">置顶</button>'+
                      '<button class="link" data-act="play">切歌</button>'+
                      '<button class="link danger" data-act="remove">删除</button></span>';
                  return '<div class="item" data-index="'+s.index+'">'+
                    '<span class="txt">'+escHtml(s.title)+' - '+escHtml(s.artist||'')+
                    '<span class="sub">['+escHtml(s.source||'')+']</span></span>'+actions+'</div>';
                }).join('');
                el.querySelectorAll('.item[data-index]').forEach(function(row){
                  var idx=row.getAttribute('data-index');
                  var top=row.querySelector('button[data-act="top"]');
                  var play=row.querySelector('button[data-act="play"]');
                  var rm=row.querySelector('button[data-act="remove"]');
                  if(top)top.addEventListener('click',function(){orderTop(idx);});
                  if(play)play.addEventListener('click',function(){orderPlay(idx);});
                  if(rm)rm.addEventListener('click',function(){orderRemove(idx);});
                });
              }).catch(function(){
                document.getElementById('orderQueue').innerHTML='<div class="item"><span class="txt">加载失败</span></div>';
              });
            }
            window.orderTop=function(index){
              fetch('/order/top',{method:'POST',
                headers:{'Content-Type':'application/x-www-form-urlencoded'},
                body:'index='+index}).then(function(){loadOrder();});
            };
            window.orderPlay=function(index){
              fetch('/order/play',{method:'POST',
                headers:{'Content-Type':'application/x-www-form-urlencoded'},
                body:'index='+encodeURIComponent(index)})
                .then(function(r){if(!r.ok){return r.text().then(function(t){alert(t||'切歌失败');});}})
                .catch(function(){})
                .then(function(){loadOrder();});
            };
            window.orderRemove=function(index){
              if(!confirm('确定要从 K 歌歌单中删除这首歌吗？'))return;
              fetch('/order/remove',{method:'POST',
                headers:{'Content-Type':'application/x-www-form-urlencoded'},
                body:'index='+index}).then(function(){loadOrder();});
            };
            setInterval(function(){loadOrder();},5000);
            loadOrder();
            </script>
            </body></html>
        """.trimIndent()
    }
}
