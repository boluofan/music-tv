package top.boluofan.musictv.ui.config

import fi.iki.elonen.NanoHTTPD
import java.net.URI
import java.util.HashMap

/**
 * 局域网 Web 服务：手机扫码打开配置页，填写服务器地址/账号/密码并提交触发登录；
 * 加速源页签可配置 GitHub 更新代理（空串 = 直连），用户配置优先于内置代理池。
 */
class ConfigWebServer(
    port: Int,
    private val onConfig: (server: String, username: String, password: String, rememberMe: Boolean) -> Unit,
    private val onProxyConfig: ((proxy: String) -> Unit)? = null,
    private val initialProxy: String = ""
) : NanoHTTPD(port) {

    override fun serve(session: IHTTPSession): Response {
        if (session.method == Method.POST && session.uri == "/submit") {
            session.parseBody(HashMap())
            val params = session.parameters
            val server = params["server"]?.firstOrNull()?.trim().orEmpty()
            val username = params["username"]?.firstOrNull()?.trim().orEmpty()
            val password = params["password"]?.firstOrNull().orEmpty()
            val rememberMe = params["remember_me"]?.firstOrNull() == "on"
            return if (server.isBlank() || username.isBlank() || password.isBlank()) {
                html(Response.Status.BAD_REQUEST, resultPage("配置失败", "请完整填写服务器地址、账号和密码。"))
            } else {
                onConfig(server, username, password, rememberMe)
                html(Response.Status.OK, resultPage("已提交", "电视端正在登录，请查看电视屏幕。"))
            }
        }
        if (session.method == Method.POST && session.uri == "/proxy") {
            session.parseBody(HashMap())
            val raw = session.parameters["proxy"]?.firstOrNull()?.trim().orEmpty()
            if (raw.isNotBlank() && normalizeProxy(raw) == null) {
                return text(Response.Status.BAD_REQUEST, "代理地址需为 http(s):// 开头的有效网址。")
            }
            val onProxyConfig = onProxyConfig
                ?: return text(Response.Status.BAD_REQUEST, "电视端未开启代理配置。")
            val value = normalizeProxy(raw).orEmpty()
            onProxyConfig(value)
            // 返回纯文本：前端 fetch 直接写入页内状态区，不跳转整页
            return text(
                Response.Status.OK,
                if (value.isBlank()) "已恢复直连，后续更新不使用代理。"
                else "代理源已保存，后续更新优先使用：$value"
            )
        }
        return html(Response.Status.OK, page(initialProxy))
    }

    private fun html(status: Response.Status, content: String): Response =
        newFixedLengthResponse(status, "text/html; charset=utf-8", content)

    private fun text(status: Response.Status, content: String): Response =
        newFixedLengthResponse(status, "text/plain; charset=utf-8", content)

    companion object {
        private const val AI_PROMPT =
            "请帮我找几个目前可用的 GitHub 文件加速/反代服务（GitHub proxy mirror），" +
                "要求：1) 免费、无需注册；2) 支持代理 github.com 和 raw.githubusercontent.com 的文件下载；" +
                "3) 用法是在原始 URL 前拼接代理前缀，如 https://代理地址/https://github.com/...。" +
                "请给出 3-5 个可用的代理地址（以 https:// 开头、/ 结尾），并注明各自的特点。"

        fun localIpAddress(): String? =
            java.net.NetworkInterface.getNetworkInterfaces().asSequence()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.asSequence() }
                .filterIsInstance<java.net.Inet4Address>()
                .firstOrNull { it.isSiteLocalAddress }
                ?.hostAddress

        /** 代理前缀归一化：http(s) 协议 + 非空主机，统一补尾部 /；空串表示直连。 */
        private fun normalizeProxy(raw: String): String? {
            val value = raw.trim()
            if (value.isBlank()) return ""
            val uri = runCatching { URI(value) }.getOrNull() ?: return null
            if (uri.scheme !in setOf("http", "https") || uri.host.isNullOrBlank()) return null
            return if (value.endsWith("/")) value else "$value/"
        }

        private fun resultPage(title: String, message: String) = """
            <!DOCTYPE html><html lang="zh"><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
            <meta name="theme-color" content="#f2f2f7" media="(prefers-color-scheme: light)">
            <meta name="theme-color" content="#000000" media="(prefers-color-scheme: dark)">
            <title>$title</title>
            <style>
            :root{--bg:#f2f2f7;--card:#fff;--label:#000;--secondary:rgba(60,60,67,.6);--tint:#007aff}
            @media (prefers-color-scheme:dark){:root{--bg:#000;--card:#1c1c1e;--label:#fff;
            --secondary:rgba(235,235,245,.6);--tint:#0a84ff}}
            *{box-sizing:border-box;-webkit-tap-highlight-color:transparent}
            body{margin:0;background:var(--bg);color:var(--label);
            font:17px/1.35 -apple-system,BlinkMacSystemFont,"SF Pro Text","PingFang SC","HarmonyOS Sans SC",system-ui,sans-serif;
            display:flex;flex-direction:column;align-items:center;justify-content:center;min-height:90vh;padding:16px}
            .card{width:100%;max-width:420px;background:var(--card);border-radius:16px;padding:28px 20px;text-align:center;
            box-shadow:0 1px 3px rgba(0,0,0,.06)}
            h2{margin:0 0 10px;font-size:22px;font-weight:700;color:var(--tint)}
            p{margin:0;color:var(--secondary);font-size:15px}
            a{display:inline-block;margin-top:22px;color:var(--tint);text-decoration:none;font-weight:600}
            </style></head><body><div class="card"><h2>$title</h2><p>$message</p><a href="/">返回配置页</a></div></body></html>
        """.trimIndent()

        /** 把 Kotlin 字符串转成可安全嵌入 <script> 的 JS 字符串字面量。 */
        private fun jsString(value: String): String {
            val escaped = value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
            return "\"$escaped\""
        }

        private fun page(initialProxy: String): String {
            val promptJs = jsString(AI_PROMPT)
            val proxyJs = jsString(initialProxy)
            return """
            <!DOCTYPE html><html lang="zh"><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
            <meta name="theme-color" content="#f2f2f7" media="(prefers-color-scheme: light)">
            <meta name="theme-color" content="#000000" media="(prefers-color-scheme: dark)">
            <title>菠萝音乐 · 扫码配置</title>
            <style>
            :root{--bg:#f2f2f7;--card:#fff;--label:#000;--secondary:rgba(60,60,67,.6);
            --tertiary:rgba(60,60,67,.3);--sep:rgba(60,60,67,.18);--tint:#007aff;
            --fill:rgba(118,118,128,.12);--danger:#ff3b30;--bar:rgba(249,249,249,.82);
            --bar-line:rgba(0,0,0,.14);--tabbar:calc(56px + env(safe-area-inset-bottom))}
            @media (prefers-color-scheme:dark){:root{--bg:#000;--card:#1c1c1e;--label:#fff;
            --secondary:rgba(235,235,245,.6);--tertiary:rgba(235,235,245,.3);--sep:rgba(84,84,88,.6);
            --tint:#0a84ff;--fill:rgba(118,118,128,.24);--danger:#ff453a;
            --bar:rgba(22,22,22,.82);--bar-line:rgba(255,255,255,.12)}}
            *{box-sizing:border-box;-webkit-tap-highlight-color:transparent}
            html{-webkit-text-size-adjust:100%}
            body{margin:0;background:var(--bg);color:var(--label);
            font:17px/1.35 -apple-system,BlinkMacSystemFont,"SF Pro Text","PingFang SC","HarmonyOS Sans SC",system-ui,sans-serif}
            button,input{font:inherit;color:inherit}
            [hidden]{display:none!important}
            main{max-width:720px;margin:0 auto;padding:env(safe-area-inset-top) 16px calc(var(--tabbar) + 32px)}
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
            button.item:active,a.item:active,label.item:active{background:var(--fill)}
            .item .txt{flex:1;min-width:0}
            .item .sub{display:block;font-size:13px;color:var(--secondary);margin-top:2px;line-height:1.35}
            .item .name{flex:none;width:80px;color:var(--label)}
            .field input{flex:1;min-width:0;font-size:16px;background:none;border:0;outline:none;padding:0}
            .field input::placeholder{color:var(--tertiary)}
            .link{appearance:none;border:0;background:none;color:var(--tint);padding:0;cursor:pointer;
            font-size:15px;font-weight:600;white-space:nowrap}
            .switch{appearance:none;-webkit-appearance:none;position:relative;flex-shrink:0;width:51px;height:31px;margin:0;
            border-radius:16px;background:var(--fill);cursor:pointer}
            .switch::after{content:"";position:absolute;top:2px;left:2px;width:27px;height:27px;border-radius:50%;background:#fff;
            box-shadow:0 3px 8px rgba(0,0,0,.15),0 1px 1px rgba(0,0,0,.16);transition:transform .25s cubic-bezier(.23,1,.32,1)}
            .switch:checked{background:#34c759}
            .switch:checked::after{transform:translateX(20px)}
            .btn{display:flex;align-items:center;justify-content:center;gap:8px;width:100%;padding:14px;border:0;
            border-radius:12px;background:var(--tint);color:#fff;font-weight:600;text-decoration:none;cursor:pointer;margin-top:12px}
            .btn:active{opacity:.8}
            nav{position:fixed;left:0;right:0;bottom:0;z-index:10;height:var(--tabbar);padding-bottom:env(safe-area-inset-bottom);
            display:flex;justify-content:center;background:var(--bar);box-shadow:0 -.5px 0 var(--bar-line);
            -webkit-backdrop-filter:saturate(180%) blur(20px);backdrop-filter:saturate(180%) blur(20px)}
            nav button{flex:1;max-width:160px;border:0;background:none;padding:8px 0 0;color:var(--secondary);
            display:flex;flex-direction:column;align-items:center;gap:2px;font-size:10.5px;font-weight:500;cursor:pointer}
            nav button[aria-selected="true"]{color:var(--tint)}
            @media (hover:hover) and (pointer:fine){button.item:hover,a.item:hover,label.item:hover{background:var(--fill)}}
            @media (min-width:900px){main{max-width:1000px;padding-left:40px;padding-right:40px}}
            </style></head><body>
            <main>
            <header><h1>菠萝音乐</h1><p>局域网配置 · 手机扫码即可管理</p></header>
            <section id="panelConfig">
              <h2>登录配置</h2>
              <div class="list">
                <form id="configForm" method="post" action="/submit">
                  <label class="item field"><span class="name">服务器</span><input name="server" type="url" placeholder="http://192.168.x.x:9527" required></label>
                  <label class="item field"><span class="name">账号</span><input name="username" type="text" placeholder="管理控制台中配置的用户" required></label>
                  <label class="item field"><span class="name">密码</span><input id="pw" name="password" type="password" placeholder="输入密码" required><button type="button" class="link" id="pwToggle" onclick="togglePw()">显示</button></label>
                  <label class="item"><span class="txt">记住登录<span class="sub">下次启动自动回填账号和密码</span></span><input class="switch" type="checkbox" name="remember_me" id="rememberMe"></label>
                </form>
              </div>
              <button class="btn" type="submit" form="configForm">提交到电视</button>
            </section>
            <section id="panelProxy" hidden>
              <h2>GitHub 加速源</h2>
              <div class="list">
                <label class="item field"><span class="name">代理地址</span><input id="proxyInput" type="url" placeholder="https://your-proxy.com/" spellcheck="false"></label>
                <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;padding:0 16px 12px;
                font-size:13px;color:var(--secondary)">
                  <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" style="flex-shrink:0"><circle cx="12" cy="12" r="9"/><path d="M12 11v5M12 8h.01"/></svg>
                  <button class="link" type="button" style="font-size:13px;font-weight:400" onclick="copyPrompt()">复制 Prompt 让 AI 帮你找</button>
                  <span style="color:var(--tertiary)">·</span>
                  <a class="link" style="font-size:13px;font-weight:400" href="https://chat.deepseek.com/" target="_blank" rel="noopener" onclick="copyPrompt()">DeepSeek</a>
                  <span style="color:var(--tertiary)">·</span>
                  <a class="link" style="font-size:13px;font-weight:400" href="https://chat.qwen.ai/" target="_blank" rel="noopener" onclick="copyPrompt()">千问</a>
                </div>
              </div>
              <p class="foot" id="copyStatus"></p>
              <p class="foot" id="proxyStatus"></p>
              <button class="btn" type="button" onclick="saveProxy()">保存代理源</button>
              <p class="foot">留空并保存即可恢复直连</p>
            </section>
            <p class="foot">遇到问题？<a class="link" href="https://github.com/boluofan/music-tv/issues" target="_blank" rel="noopener">问题反馈</a></p>
            </main>
            <nav role="tablist">
              <button role="tab" id="tabConfig" aria-selected="true" onclick="showTab('config')"><svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"><path d="M4 7h10M18 7h2M4 17h2M10 17h10"/><circle cx="16" cy="7" r="2"/><circle cx="8" cy="17" r="2"/></svg><span>配置</span></button>
              <button role="tab" id="tabProxy" aria-selected="false" onclick="showTab('proxy')"><svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M13 2L4 14h7l-1 8 9-12h-7l1-8z"/></svg><span>加速源</span></button>
            </nav>
            <script>
            var aiPrompt = $promptJs;
            function showTab(name){
              ['Config','Proxy'].forEach(function(t){
                var k=t.toLowerCase(), on=name===k;
                document.getElementById('tab'+t).setAttribute('aria-selected',on?'true':'false');
                document.getElementById('panel'+t).hidden=!on;
              });
              if(name==='proxy')initProxy();
            }
            function initProxy(){
              document.getElementById('proxyInput').value=$proxyJs;
            }
            function setStatus(el,msg,ok){
              el.textContent=msg;
              el.className=ok===undefined?'foot':(ok?'foot':'foot err');
            }
            function saveProxy(){
              var value=document.getElementById('proxyInput').value.trim();
              var status=document.getElementById('proxyStatus');
              setStatus(status,'保存中...');
              fetch('/proxy',{method:'POST',
                headers:{'Content-Type':'application/x-www-form-urlencoded'},
                body:'proxy='+encodeURIComponent(value)})
                .then(function(r){return r.text().then(function(t){setStatus(status,t,r.ok);});})
                .catch(function(){setStatus(status,'保存失败，请确认电视端仍在本页面',false);});
            }
            function copyPrompt(){
              var status=document.getElementById('copyStatus');
              var done=function(){setStatus(status,'已复制，粘贴到 AI 对话框即可');setTimeout(function(){status.textContent='';},3000);};
              var fallback=function(){
                var ta=document.createElement('textarea');
                ta.value=aiPrompt;ta.style.position='fixed';ta.style.opacity='0';
                document.body.appendChild(ta);ta.focus();ta.select();
                try{document.execCommand('copy');done();}
                catch(e){setStatus(status,'复制失败，请稍后重试',false);}
                document.body.removeChild(ta);
              };
              if(navigator.clipboard&&navigator.clipboard.writeText){
                navigator.clipboard.writeText(aiPrompt).then(done,fallback);
              }else fallback();
            }
            function togglePw(){
              var input=document.getElementById('pw'),btn=document.getElementById('pwToggle');
              var show=input.type==='password';
              input.type=show?'text':'password';
              btn.textContent=show?'隐藏':'显示';
            }
            showTab(location.hash==='#proxy'?'proxy':'config');
            </script>
            </body></html>
        """.trimIndent()
        }
    }
}
