package top.boluofan.musictv.ui.components

/**
 * 所有局域网扫码网页唯一的 HTML 骨架与样式来源。
 *
 * 新增扫码页面必须调用 [page] 或 [resultPage]，不要在页面里内联 <style>。
 * [ScanPageStyleTest]（app/src/test）会扫描源码并强制这条约束。
 */
object ScanPageHtml {

    /** 共用样式：深浅色自适应、iOS 分组列表、按钮、开关、底部标签栏、居中结果卡片。 */
    private val BASE_CSS = """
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
        button,input,select{font:inherit;color:inherit}
        [hidden]{display:none!important}
        main{max-width:720px;margin:0 auto;padding:calc(env(safe-area-inset-top) + 28px) 16px calc(env(safe-area-inset-bottom) + 32px)}
        main.with-tabbar{padding-bottom:calc(var(--tabbar) + 32px)}
        header{padding:0 4px 4px}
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
        .item .txt{flex:1;min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
        .item .sub{display:block;font-size:13px;color:var(--secondary);margin-top:2px;line-height:1.35;
        overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
        .item .name{flex:none;width:72px;color:var(--label)}
        .field input,.field select{flex:1;min-width:0;font-size:16px;background:none;border:0;outline:none;padding:0}
        .field input::placeholder{color:var(--tertiary)}
        .field select{appearance:none;-webkit-appearance:none;text-align:right;color:var(--tint);font-weight:600}
        .link{appearance:none;border:0;background:none;color:var(--tint);padding:0;cursor:pointer;
        font-size:15px;font-weight:600;white-space:nowrap}
        .link.danger{color:var(--danger)}
        .switch{appearance:none;-webkit-appearance:none;position:relative;flex-shrink:0;width:51px;height:31px;margin:0;
        border-radius:16px;background:var(--fill);cursor:pointer}
        .switch::after{content:"";position:absolute;top:2px;left:2px;width:27px;height:27px;border-radius:50%;background:#fff;
        box-shadow:0 3px 8px rgba(0,0,0,.15),0 1px 1px rgba(0,0,0,.16);transition:transform .25s cubic-bezier(.23,1,.32,1)}
        .switch:checked{background:#34c759}
        .switch:checked::after{transform:translateX(20px)}
        .btn{display:flex;align-items:center;justify-content:center;gap:8px;width:100%;padding:14px;border:0;
        border-radius:12px;background:var(--tint);color:#fff;font-weight:600;text-decoration:none;cursor:pointer;margin-top:12px}
        .btn:active{opacity:.8}
        .actions{display:flex;gap:14px;flex:none}
        nav{position:fixed;left:0;right:0;bottom:0;z-index:10;height:var(--tabbar);padding-bottom:env(safe-area-inset-bottom);
        display:flex;justify-content:center;background:var(--bar);box-shadow:0 -.5px 0 var(--bar-line);
        -webkit-backdrop-filter:saturate(180%) blur(20px);backdrop-filter:saturate(180%) blur(20px)}
        nav button{flex:1;max-width:160px;border:0;background:none;padding:8px 0 0;color:var(--secondary);
        display:flex;flex-direction:column;align-items:center;gap:2px;font-size:10.5px;font-weight:500;cursor:pointer}
        nav button[aria-selected="true"]{color:var(--tint)}
        .center{display:flex;flex-direction:column;align-items:center;justify-content:center;min-height:90vh;padding:16px}
        .card{width:100%;max-width:420px;background:var(--card);border-radius:16px;padding:28px 20px;text-align:center;
        box-shadow:0 1px 3px rgba(0,0,0,.06)}
        .card h2{margin:0 0 10px;font-size:22px;font-weight:700;color:var(--tint)}
        .card p{margin:0;color:var(--secondary);font-size:15px;word-break:break-all}
        .card a{display:inline-block;margin-top:22px;color:var(--tint);text-decoration:none;font-weight:600}
        .card .name{color:var(--secondary);font-size:14px;word-break:break-all;margin:0 0 20px}
        .card .btn{margin-top:20px}
        @media (hover:hover) and (pointer:fine){button.item:hover,a.item:hover,label.item:hover{background:var(--fill)}}
        @media (min-width:900px){main{max-width:1000px;padding-left:40px;padding-right:40px}}
    """.trimIndent()

    /**
     * 生成扫码页。body 从 <main> 或居中卡片开始，脚本可直接写在 body 内。
     * 有底部标签栏的页面给 main 加 class="with-tabbar"。
     */
    fun page(title: String, body: String): String = """
        <!DOCTYPE html><html lang="zh"><head><meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
        <meta name="theme-color" content="#f2f2f7" media="(prefers-color-scheme: light)">
        <meta name="theme-color" content="#000000" media="(prefers-color-scheme: dark)">
        <title>${escapeHtml(title)}</title>
        <style>
        $BASE_CSS
        </style></head><body>
        ${body.trimIndent()}
        </body></html>
    """.trimIndent()

    /** 统一的提交结果页，文字自动转义。 */
    fun resultPage(
        title: String,
        message: String,
        backLabel: String = "返回配置页"
    ): String = page(title, """
        <div class="center"><div class="card">
          <h2>${escapeHtml(title)}</h2>
          <p>${escapeHtml(message)}</p>
          <a href="/">${escapeHtml(backLabel)}</a>
        </div></div>
    """.trimIndent())

    private fun escapeHtml(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")
}
