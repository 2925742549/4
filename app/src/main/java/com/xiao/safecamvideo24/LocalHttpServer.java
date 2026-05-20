package com.xiao.safecamvideo24;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.net.URLDecoder;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;

import fi.iki.elonen.NanoHTTPD;

final class LocalHttpServer extends NanoHTTPD {
    private final Context appContext;
    private final String serverPin;
    private final SimpleDateFormat displayFmt =
            new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);

    LocalHttpServer(Context context, int port, String pin) {
        super(port);
        this.appContext = context.getApplicationContext();
        this.serverPin = pin;
    }

    @Override
    public Response serve(IHTTPSession session) {
        String uri = session.getUri();
        Map<String, String> params = session.getParms();

        String currentPin = AppSettings.pin(appContext);
        if (!currentPin.equals(params.get("pin")) && !serverPin.equals(params.get("pin"))) {
            return html(Response.Status.UNAUTHORIZED,
                    "<h2>401 PIN required</h2><p>请在地址后加：<code>?pin=你的PIN</code></p>");
        }

        if ("/snapshot.jpg".equals(uri)) return snapshot();
        if ("/videos".equals(uri)) return videosPage();
        if ("/api/videos".equals(uri)) return videosJson();
        if (uri != null && uri.startsWith("/video/")) return videoFile(uri);
        if ("/settings".equals(uri)) return settingsPage(params);
        if ("/guide".equals(uri)) return guidePage();

        return livePage();
    }

    private Response snapshot() {
        byte[] jpeg = FrameStore.latestJpeg.get();
        if (jpeg == null) {
            return newFixedLengthResponse(Response.Status.NO_CONTENT, "text/plain", "Camera is starting...");
        }
        Response res = newFixedLengthResponse(
                Response.Status.OK,
                "image/jpeg",
                new ByteArrayInputStream(jpeg),
                jpeg.length
        );
        res.addHeader("Cache-Control", "no-store, no-cache, must-revalidate, max-age=0");
        return res;
    }

    private Response videoFile(String uri) {
        try {
            String name = URLDecoder.decode(uri.substring("/video/".length()), "UTF-8");
            if (name.contains("/") || name.contains("\\") || !name.endsWith(".mp4")) {
                return html(Response.Status.BAD_REQUEST, "<h2>Bad file name</h2>");
            }
            File f = new File(VideoManager.dir(appContext), name);
            if (!f.exists()) return html(Response.Status.NOT_FOUND, "<h2>Not found</h2>");
            Response res = newFixedLengthResponse(
                    Response.Status.OK,
                    "video/mp4",
                    new FileInputStream(f),
                    f.length()
            );
            res.addHeader("Cache-Control", "no-store");
            return res;
        } catch (Exception e) {
            return html(Response.Status.INTERNAL_ERROR, "<h2>Error reading file</h2>");
        }
    }

    private Response livePage() {
        String p = esc(AppSettings.pin(appContext));
        String recordingText = AppSettings.videoRecording(appContext) ? "ON" : "OFF";
        String torchText = AppSettings.torchEnabled(appContext) ? "ON" : "OFF";

        String html = pageStart("SafeCam Video 24", p)
                + "<main class='wrap'>"
                + "<section class='hero'><div><h1>Live Monitor</h1><p>实时预览 · MP4 分段录像 · 远程设置</p></div><a class='pill' href='/settings?pin=" + p + "'>设置</a></section>"
                + "<section class='card'><img id='cam' alt='camera frame' src='/snapshot.jpg?pin=" + p + "&t=0'></section>"
                + "<section class='grid'>"
                + stat("MP4录像", recordingText)
                + stat("视频质量", AppSettings.videoQuality(appContext))
                + stat("分段", AppSettings.segmentMinutes(appContext) + " 分钟")
                + stat("保留", AppSettings.retentionHours(appContext) + " 小时")
                + stat("已用", VideoManager.humanSize(VideoManager.totalBytes(appContext)))
                + stat("补光", torchText)
                + "</section>"
                + "<section class='actions'><button onclick='toggle()'>暂停 / 继续预览</button><a class='btn' href='/videos?pin=" + p + "'>查看录像</a><a class='btn ghost' href='/guide?pin=" + p + "'>说明</a></section>"
                + "</main>"
                + "<script>let on=true;function loop(){if(on){document.getElementById('cam').src='/snapshot.jpg?pin=" + p + "&t='+Date.now();}setTimeout(loop,500);}loop();function toggle(){on=!on;}</script>"
                + "</body></html>";
        return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", html);
    }

    private Response settingsPage(Map<String, String> params) {
        String saved = "";
        if ("1".equals(params.get("save"))) {
            saveRemoteSettings(params);
            saved = "<div class='ok'>已保存。视频质量、端口修改后建议在摄像头手机上 STOP 再 START；其他参数会逐步生效。</div>";
        }

        String p = esc(AppSettings.pin(appContext));
        String q = AppSettings.videoQuality(appContext);
        String html = pageStart("Remote Settings", p)
                + "<main class='wrap'><section class='hero'><div><h1>远程设置</h1><p>摄像头固定后，用另一台手机调参数</p></div><a class='pill' href='/?pin=" + p + "'>返回实时</a></section>"
                + "<section class='card'>"
                + saved
                + "<form method='get' action='/settings'>"
                + "<input type='hidden' name='save' value='1'>"
                + field("当前 PIN / 新 PIN", "pin", "text", p)
                + field("端口，默认 8080，改后需重启服务", "port", "number", String.valueOf(AppSettings.port(appContext)))
                + checkbox("videoRecording", "开启 MP4 分段录像", AppSettings.videoRecording(appContext))
                + selectQuality(q)
                + field("每段视频分钟数，建议 5-10 分钟", "segmentMinutes", "number", String.valueOf(AppSettings.segmentMinutes(appContext)))
                + field("保留小时数，例如 72 / 168 / 720", "retentionHours", "number", String.valueOf(AppSettings.retentionHours(appContext)))
                + field("最大占用空间 MB，例如 60000≈60GB，100000≈100GB", "maxStorageMb", "number", String.valueOf(AppSettings.maxStorageMb(appContext)))
                + checkbox("torch", "打开手机手电筒补光", AppSettings.torchEnabled(appContext))
                + checkbox("previewNight", "实时预览低光增强，不影响 MP4 原始录像", AppSettings.previewNight(appContext))
                + checkbox("previewGray", "实时预览黑白增强，不影响 MP4 原始录像", AppSettings.previewGray(appContext))
                + field("实时预览提亮强度 0-100", "brightness", "number", String.valueOf(AppSettings.previewBrightness(appContext)))
                + field("实时预览对比增强 0-100", "contrast", "number", String.valueOf(AppSettings.previewContrast(appContext)))
                + checkbox("autoStart", "开机后自动启动监控服务", AppSettings.autoStart(appContext))
                + "<button type='submit'>保存远程设置</button>"
                + "</form>"
                + "<div class='note'><b>说明：</b>这版是 MP4 分段录像，不再用 1 秒一张 JPG 伪录像。实际帧率由手机摄像头和系统编码器决定，通常为 24/30fps。</div>"
                + "</section></main></body></html>";
        return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", html);
    }

    private void saveRemoteSettings(Map<String, String> p) {
        SharedPreferences.Editor e = AppSettings.prefs(appContext).edit();
        String newPin = safeString(p.get("pin"), AppSettings.pin(appContext));
        if (newPin.length() < 4) newPin = AppSettings.pin(appContext);

        e.putString(AppSettings.KEY_PIN, newPin);
        e.putInt(AppSettings.KEY_PORT, AppSettings.clamp(parseInt(p.get("port"), AppSettings.port(appContext)), 1024, 65535));
        e.putBoolean(AppSettings.KEY_VIDEO_RECORDING, "on".equals(p.get("videoRecording")));
        e.putString(AppSettings.KEY_VIDEO_QUALITY, safeQuality(p.get("quality")));
        e.putInt(AppSettings.KEY_SEGMENT_MINUTES, AppSettings.clamp(parseInt(p.get("segmentMinutes"), 5), 1, 60));
        e.putInt(AppSettings.KEY_RETENTION_HOURS, AppSettings.clamp(parseInt(p.get("retentionHours"), 72), 1, 24 * 30));
        e.putInt(AppSettings.KEY_MAX_STORAGE_MB, AppSettings.clamp(parseInt(p.get("maxStorageMb"), 60000), 100, 102400));
        e.putBoolean(AppSettings.KEY_TORCH, "on".equals(p.get("torch")));
        e.putBoolean(AppSettings.KEY_PREVIEW_NIGHT, "on".equals(p.get("previewNight")));
        e.putBoolean(AppSettings.KEY_PREVIEW_GRAY, "on".equals(p.get("previewGray")));
        e.putInt(AppSettings.KEY_PREVIEW_BRIGHTNESS, AppSettings.clamp(parseInt(p.get("brightness"), 35), 0, 100));
        e.putInt(AppSettings.KEY_PREVIEW_CONTRAST, AppSettings.clamp(parseInt(p.get("contrast"), 20), 0, 100));
        e.putBoolean(AppSettings.KEY_AUTO_START, "on".equals(p.get("autoStart")));
        e.apply();
    }

    private Response videosPage() {
        String p = esc(AppSettings.pin(appContext));
        String html = pageStart("Video Replay", p)
                + "<main class='wrap'><section class='hero'><div><h1>MP4 录像回放</h1><p>按时间分段保存，旧文件自动清理</p></div><a class='pill' href='/?pin=" + p + "'>返回实时</a></section>"
                + "<section class='card'><video id='player' controls playsinline style='width:100%;border-radius:18px;background:#000'></video><div id='list' class='list'>加载中...</div></section>"
                + "</main>"
                + "<script>"
                + "const pin='" + p + "';"
                + "fetch('/api/videos?pin='+pin+'&t='+Date.now()).then(r=>r.json()).then(d=>{let items=d.items||[];let el=document.getElementById('list');if(!items.length){el.innerHTML='<p>暂无录像。运行几分钟后再刷新。</p>';return;}el.innerHTML=items.slice().reverse().map(x=>'<button class=\"row\" onclick=\"play(\\''+x.name+'\\')\">'+x.time+' ｜ '+x.size+'</button>').join('');play(items[items.length-1].name);});"
                + "function play(n){document.getElementById('player').src='/video/'+encodeURIComponent(n)+'?pin='+pin+'&t='+Date.now();document.getElementById('player').play().catch(()=>{});}"
                + "</script></body></html>";
        return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", html);
    }

    private Response videosJson() {
        File[] files = VideoManager.list(appContext);
        StringBuilder sb = new StringBuilder();
        sb.append("{\"items\":[");
        boolean first = true;
        for (File f : files) {
            if (!first) sb.append(",");
            first = false;
            sb.append("{\"name\":\"").append(json(f.getName())).append("\",");
            sb.append("\"time\":\"").append(json(displayFmt.format(new Date(f.lastModified())))).append("\",");
            sb.append("\"size\":\"").append(json(VideoManager.humanSize(f.length()))).append("\"}");
        }
        sb.append("]}");
        return newFixedLengthResponse(Response.Status.OK, "application/json; charset=utf-8", sb.toString());
    }

    private Response guidePage() {
        String p = esc(AppSettings.pin(appContext));
        String html = pageStart("Guide", p)
                + "<main class='wrap'><section class='hero'><div><h1>使用说明</h1><p>MP4 分段录像版</p></div><a class='pill' href='/?pin=" + p + "'>返回实时</a></section>"
                + "<section class='card'><h2>关于 24fps</h2><p>这版使用系统视频编码录制 MP4，真实效果会接近普通手机录像。实际帧率由手机相机和编码器决定，常见为 24fps 或 30fps。</p><h2>建议参数</h2><p>质量 HD，每段 5 分钟，保留 72-168 小时，空间上限 60000-100000MB。</p><h2>外出观看</h2><p>建议使用 Tailscale / ZeroTier，不要直接公网映射端口。</p></section>"
                + "</main></body></html>";
        return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", html);
    }

    private String pageStart(String title, String p) {
        return "<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<title>" + esc(title) + "</title>" + css() + "</head><body>"
                + "<header><div class='brand'>● SafeCam Video 24</div><nav>"
                + "<a href='/?pin=" + p + "'>实时</a>"
                + "<a href='/videos?pin=" + p + "'>录像</a>"
                + "<a href='/settings?pin=" + p + "'>设置</a>"
                + "<a href='/guide?pin=" + p + "'>说明</a>"
                + "</nav></header>";
    }

    private Response html(Response.Status status, String body) {
        return newFixedLengthResponse(status, "text/html; charset=utf-8",
                "<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'>" + css() + "</head><body><main class='wrap'><section class='card'>" + body + "</section></main></body></html>");
    }

    private static String stat(String k, String v) {
        return "<div class='stat'><span>" + esc(k) + "</span><b>" + esc(v) + "</b></div>";
    }

    private static String field(String label, String name, String type, String value) {
        return "<label>" + esc(label) + "</label><input name='" + name + "' type='" + type + "' value='" + esc(value) + "'>";
    }

    private static String checkbox(String name, String label, boolean checked) {
        return "<label class='check'><input type='checkbox' name='" + name + "'" + (checked ? " checked" : "") + "> " + esc(label) + "</label>";
    }

    private static String selectQuality(String q) {
        return "<label>视频质量</label><select name='quality'>"
                + opt("SD", "SD 省空间", q)
                + opt("HD", "HD 推荐", q)
                + opt("FHD", "FHD 更清晰更占空间", q)
                + "</select>";
    }

    private static String opt(String v, String label, String current) {
        return "<option value='" + v + "'" + (v.equals(current) ? " selected" : "") + ">" + label + "</option>";
    }

    private static int parseInt(String s, int fallback) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return fallback; }
    }

    private static String safeString(String s, String fallback) {
        if (s == null) return fallback;
        return s.trim();
    }

    private static String safeQuality(String s) {
        if ("SD".equals(s) || "HD".equals(s) || "FHD".equals(s)) return s;
        return "HD";
    }

    private static String css() {
        return "<style>"
                + ":root{--bg:#090f1d;--card:#111827;--blue:#2563eb;--cyan:#06b6d4;--txt:#f8fafc;--mut:#94a3b8;}"
                + "*{box-sizing:border-box}body{margin:0;background:radial-gradient(circle at top,#19345f 0,#090f1d 42%,#050816 100%);color:var(--txt);font-family:Inter,Arial,'Noto Sans SC',sans-serif;}"
                + "header{position:sticky;top:0;z-index:5;display:flex;justify-content:space-between;align-items:center;padding:14px 18px;background:rgba(9,15,29,.78);backdrop-filter:blur(14px);border-bottom:1px solid rgba(255,255,255,.08)}"
                + ".brand{font-weight:800;letter-spacing:.3px}nav a{color:#dbeafe;text-decoration:none;margin-left:12px;font-size:14px}"
                + ".wrap{width:min(1050px,100%);margin:auto;padding:18px}.hero{display:flex;align-items:center;justify-content:space-between;margin:12px 0 16px;padding:18px;border-radius:24px;background:linear-gradient(135deg,rgba(37,99,235,.35),rgba(6,182,212,.16));border:1px solid rgba(255,255,255,.12)}"
                + "h1{font-size:28px;margin:0 0 6px}h2{margin:8px 0 12px}.hero p,p,li{color:#cbd5e1;line-height:1.6}.pill{padding:10px 14px;border-radius:999px;background:rgba(255,255,255,.14);color:white;text-decoration:none;border:1px solid rgba(255,255,255,.18)}"
                + ".card{background:linear-gradient(180deg,rgba(17,24,39,.96),rgba(15,23,42,.94));border:1px solid rgba(255,255,255,.10);box-shadow:0 18px 50px rgba(0,0,0,.35);border-radius:26px;padding:16px;margin-bottom:16px}"
                + "img{width:100%;max-height:72vh;object-fit:contain;background:#020617;border-radius:18px;border:1px solid rgba(255,255,255,.08)}"
                + ".grid{display:grid;grid-template-columns:repeat(3,1fr);gap:12px}.stat{background:rgba(15,23,42,.82);border:1px solid rgba(255,255,255,.08);border-radius:18px;padding:14px}.stat span{display:block;color:var(--mut);font-size:13px}.stat b{display:block;margin-top:6px;font-size:16px}"
                + ".actions{display:flex;gap:10px;flex-wrap:wrap;margin-top:12px}button,.btn{border:0;border-radius:14px;padding:12px 16px;background:linear-gradient(135deg,var(--blue),var(--cyan));color:white;font-weight:700;text-decoration:none;font-size:15px}.ghost{background:rgba(255,255,255,.10);border:1px solid rgba(255,255,255,.12)}"
                + ".row{display:block;width:100%;text-align:left;margin:8px 0;background:rgba(255,255,255,.07)}.list{margin-top:12px}code{background:#020617;padding:3px 7px;border-radius:7px}"
                + "label{display:block;margin-top:14px;color:#dbeafe;font-weight:600}input,select{width:100%;border:1px solid rgba(255,255,255,.14);background:#020617;color:white;border-radius:14px;padding:12px;font-size:16px;margin-top:6px}.check input{width:auto;margin-right:8px}.ok,.note{background:rgba(22,163,74,.18);border:1px solid rgba(34,197,94,.35);color:#dcfce7;border-radius:16px;padding:12px;margin:12px 0}.note{background:rgba(37,99,235,.16);border-color:rgba(96,165,250,.35)}"
                + "@media(max-width:700px){.grid{grid-template-columns:repeat(2,1fr)}header{display:block}nav{margin-top:8px}nav a{margin-left:0;margin-right:10px}.hero{display:block}h1{font-size:24px}}"
                + "</style>";
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String json(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
    }
}
