package com.gaorfan.gplayerpromax.pcserver;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.jcodec.api.FrameGrab;
import org.jcodec.common.io.NIOUtils;
import org.jcodec.common.io.SeekableByteChannel;
import org.jcodec.common.model.Picture;
import org.jcodec.scale.AWTUtil;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import java.security.MessageDigest;

/**
 * GPlayer 的电脑端局域网视频服务。
 *
 * 只暴露管理页配置的共享目录，并提供 Android 客户端需要的搜索、JSON 目录、Range 视频和 JPEG 缩略图接口。
 */
public final class GPlayerPcServer {
    private static final int DEFAULT_PORT = 8787;
    private static final String SERVER_VERSION = "7.3.0";
    private static final String HEALTH = "/health";
    private static final String API_ROOTS = "/api/roots";
    private static final String API_LIST = "/api/list";
    private static final String API_SEARCH = "/api/search";
    private static final String API_MEDIA_INFO = "/api/media-info";
    private static final String API_CONFIG = "/api/config";
    private static final String API_AI_SUB_CAPABILITIES = "/api/ai-subtitles/capabilities";
    private static final String API_AI_SUB_AUDIO_CHUNK = "/api/ai-subtitles/audio-chunk";
    private static final String API_AI_SUB_WINDOW = "/api/ai-subtitles/window";
    private static final String API_AI_SUB_TRANSCRIBE_PCM = "/api/ai-subtitles/transcribe-pcm";
    private static final String MEDIA = "/media";
    private static final String MEDIA_TRANSCODED = "/media-transcoded";
    private static final String MEDIA_AUDIO_COMPAT = "/media-audio-compat";
    private static final String THUMB = "/thumb";
    private static final String THUMB_AT = "/thumb-at";
    private static final Set<String> VIDEO_EXTENSIONS = Set.of(
            ".mp4", ".mkv", ".mov", ".avi", ".webm", ".m4v", ".ts", ".m2ts", ".mts",
            ".flv", ".wmv", ".asf", ".3gp", ".3g2", ".mpg", ".mpeg", ".mpe", ".ogv",
            ".vob", ".rm", ".rmvb", ".divx", ".mxf", ".hevc", ".264", ".265"
    );
    private static final int MAX_SEARCH_RESULTS = 500;

    private final HttpServer server;
    private final ExecutorService requestExecutor;
    private final CopyOnWriteArrayList<SharedRoot> roots;
    private final int port;
    private final Path rootsConfigFile;
    private final Path thumbnailCacheDir;
    private final UUID computerId;
    private final String computerName;
    private LanDiscovery discovery;
    private final Map<String, DurationProbe> durationCache = new ConcurrentHashMap<>();
    private volatile Boolean ffmpegAvailable;
    private volatile Boolean aiWorkerAvailable;
    private volatile long aiWorkerProbedAtMs;
    private volatile SearchIndex searchIndex;

    private GPlayerPcServer(Config config) throws IOException {
        this.port = config.port;
        this.rootsConfigFile = config.rootsConfigFile;
        this.roots = new CopyOnWriteArrayList<>(loadRoots(config));
        this.thumbnailCacheDir = resolveThumbnailCacheDir();
        this.computerId = loadComputerId(rootsConfigFile.resolveSibling("computer-id"));
        String hostname = System.getenv("COMPUTERNAME");
        this.computerName = hostname == null || hostname.isBlank() ? "GPlayer 电脑" : hostname;
        this.server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        this.server.createContext("/", this::handleRequest);
        // Streaming/transcoding requests can occupy a worker for a long time. Leave enough
        // independent workers for health checks and the management page to remain responsive.
        this.requestExecutor = Executors.newFixedThreadPool(24);
        this.server.setExecutor(requestExecutor);
    }

    public static void main(String[] args) throws Exception {
        Config config = Config.fromArgs(args);
        GPlayerPcServer service = new GPlayerPcServer(config);
        Runtime.getRuntime().addShutdownHook(new Thread(service::stop));
        service.start();
        Thread.currentThread().join();
    }

    private void start() {
        server.start();
        if (computerId != null) {
            try {
                discovery = new LanDiscovery(port, computerId);
            } catch (IOException e) {
                System.err.println("无法启动局域网自动发现，仍可用地址连接：" + e.getMessage());
            }
        }
        System.out.println("GPlayer 电脑视频服务已启动，端口: " + port);
        for (String address : localAddresses()) {
            System.out.println("手机端地址: http://" + address + ":" + port + "/");
        }
        for (SharedRoot root : roots) {
            System.out.println(root.name + ": " + root.path);
            if (!Files.isDirectory(root.path)) {
                System.out.println("  警告：目录不存在或不可访问");
            }
        }
        System.out.println("按 Ctrl+C 停止服务。首次运行时请允许 Windows 防火墙访问局域网。");
    }

    private void stop() {
        if (discovery != null) discovery.close();
        server.stop(1);
        requestExecutor.shutdownNow();
    }

    private void handleRequest(HttpExchange exchange) throws IOException {
        addCorsHeaders(exchange.getResponseHeaders());
        String path = exchange.getRequestURI().getPath();
        try {
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(204, -1);
            } else if ("/".equals(path)) {
                handleManagementPage(exchange);
            } else if (HEALTH.equals(path)) {
                handleHealth(exchange);
            } else if (API_ROOTS.equals(path)) {
                handleRoots(exchange);
            } else if (API_LIST.equals(path)) {
                handleList(exchange);
            } else if (API_SEARCH.equals(path)) {
                handleSearch(exchange);
            } else if (API_MEDIA_INFO.equals(path)) {
                handleMediaInfo(exchange);
            } else if (API_CONFIG.equals(path)) {
                if ("GET".equalsIgnoreCase(exchange.getRequestMethod()) || "HEAD".equalsIgnoreCase(exchange.getRequestMethod())) {
                    handleConfig(exchange);
                } else if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                    handleConfigMutation(exchange);
                } else {
                    sendError(exchange, 405, "只支持 GET、HEAD、POST");
                }
            } else if (MEDIA.equals(path)) {
                handleMedia(exchange);
            } else if (MEDIA_TRANSCODED.equals(path)) {
                handleTranscodedMedia(exchange, false);
            } else if (MEDIA_AUDIO_COMPAT.equals(path)) {
                handleTranscodedMedia(exchange, true);
            } else if (THUMB.equals(path)) {
                handleThumb(exchange);
            } else if (THUMB_AT.equals(path)) {
                handleThumbAt(exchange);
            } else if (API_AI_SUB_CAPABILITIES.equals(path)) {
                handleAiSubCapabilities(exchange);
            } else if (API_AI_SUB_AUDIO_CHUNK.equals(path)) {
                handleAiSubAudioChunk(exchange);
            } else if (API_AI_SUB_WINDOW.equals(path)) {
                handleAiSubWindow(exchange);
            } else if (API_AI_SUB_TRANSCRIBE_PCM.equals(path)) {
                handleAiSubTranscribePcm(exchange);
            } else {
                sendError(exchange, 404, "接口不存在");
            }
        } catch (SecurityException e) {
            sendError(exchange, 403, "不允许访问这个路径");
        } catch (IllegalArgumentException e) {
            sendError(exchange, 400, e.getMessage() == null ? "请求参数错误" : e.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            sendError(exchange, 500, "电脑端服务发生错误");
        } finally {
            exchange.close();
        }
    }

    private void handleManagementPage(HttpExchange exchange) throws IOException {
        requireGetOrHead(exchange);
        String html = """
                <!doctype html>
                <html lang="zh-CN">
                <head>
                <meta charset="utf-8">
                <meta name="viewport" content="width=device-width,initial-scale=1">
                <title>GPlayer Pro Max · 电脑视频管理中心</title>
                <style>
                *{box-sizing:border-box}body{margin:0;background:#09101b;color:#eef4ff;font-family:system-ui,-apple-system,"Segoe UI","Microsoft YaHei",sans-serif}
                main{max-width:980px;margin:0 auto;padding:34px 20px 56px}h1{font-size:clamp(28px,5vw,42px);letter-spacing:-.03em;margin:14px 0 8px}h2{margin:0;font-size:20px}h3{margin:0 0 8px;font-size:16px}p{color:#9eabc0;line-height:1.65}.badge{display:inline-block;padding:7px 13px;border-radius:999px;background:#17345f;color:#83b8ff;font-size:13px}.muted{color:#8d9bb0;font-size:13px}.panel{margin-top:20px;padding:20px;border:1px solid #253750;border-radius:22px;background:#101a29;box-shadow:0 15px 45px #0003}.panelHead{display:flex;align-items:flex-start;justify-content:space-between;gap:18px;margin-bottom:16px}.status{white-space:nowrap;padding:7px 11px;border-radius:999px;background:#153c2d;color:#70e3a8;font-size:12px}.status.offline{background:#47222a;color:#ff9da8}.addresses{display:flex;flex-wrap:wrap;gap:9px;margin-top:13px}.addresses a{display:inline-block;padding:10px 12px;border-radius:12px;background:#192a40;color:#aad0ff;text-decoration:none;word-break:break-all}.addresses a:hover{background:#24446c}.roots{display:grid;grid-template-columns:repeat(auto-fit,minmax(290px,1fr));gap:13px}.root{padding:17px;border:1px solid #293c56;border-radius:17px;background:#131f30}.rootTop{display:flex;align-items:center;justify-content:space-between;gap:10px}.root code{display:block;margin:10px 0 14px;color:#9aaac0;font-size:12px;line-height:1.5;word-break:break-all}.rootActions{display:flex;gap:8px;flex-wrap:wrap}.addGrid{display:grid;grid-template-columns:1fr 190px auto;gap:10px;align-items:end}.field{display:flex;flex-direction:column;gap:6px}.field label{color:#9eabc0;font-size:12px}.field input{width:100%;height:42px;border:1px solid #334a66;border-radius:11px;background:#0a1422;color:#f2f6ff;padding:0 12px;font:inherit;outline:none}.field input:focus{border-color:#559cff;box-shadow:0 0 0 3px #559cff22}button,.button{border:0;border-radius:11px;padding:10px 13px;background:#2e80ef;color:#fff;font:inherit;font-size:13px;cursor:pointer;text-decoration:none}.secondary{background:#26364b}.danger{background:#6a2d39}.small{padding:8px 10px;font-size:12px}button:disabled{opacity:.55;cursor:wait}.empty{padding:20px;border:1px dashed #334a66;border-radius:14px;color:#9eabc0}.footer{margin-top:20px;color:#8291a6;font-size:12px;line-height:1.7}a{color:#9ac6ff}@media(max-width:700px){main{padding:22px 13px 40px}.addGrid{grid-template-columns:1fr}.panel{padding:15px}.panelHead{display:block}.status{display:inline-block;margin-top:12px}}
                </style>
                </head>
                <body><main>
                <span class="badge">GPlayer Pro Max PC Server __VERSION__</span>
                <h1>电脑视频管理中心</h1>
                <p>这里管理手机 GPlayer 可以访问的电脑视频目录。修改会立即保存，手机端下一次刷新或搜索即可看到最新内容。</p>

                <section class="panel">
                  <div class="panelHead"><div><h2>连接状态</h2><div class="muted">服务端口：__PORT__ · 自动刷新状态</div></div><span id="status" class="status">读取中…</span></div>
                  <div id="addresses" class="addresses"></div>
                  <div id="lastUpdate" class="muted" style="margin-top:12px">尚未取得服务状态</div>
                  <div id="connectionError" class="empty" style="display:none;margin-top:12px"></div>
                  <button class="secondary small" style="margin-top:12px" onclick="loadConfig()">立即重试</button>
                </section>

                <section class="panel">
                  <div class="panelHead"><div><h2>共享文件夹</h2><div class="muted">手机端只会看到下面这些目录；可添加、重命名或移除。</div></div></div>
                  <div id="roots" class="roots"><div class="empty">正在读取共享目录…</div></div>
                </section>

                <section class="panel">
                  <h2>添加共享文件夹</h2>
                  <p class="muted">填写 Windows 的完整路径，例如 D:\\Videos。目录必须真实存在。</p>
                  <div class="addGrid">
                    <div class="field"><label for="path">文件夹路径</label><input id="path" placeholder="D:\\Videos"></div>
                    <div class="field"><label for="name">显示名称（可选）</label><input id="name" placeholder="电脑视频"></div>
                    <button id="add" onclick="addRoot()">添加并保存</button>
                  </div>
                </section>

                <div class="footer">当前管理页地址是电脑本机地址；手机连接时请使用上面的局域网地址。共享配置保存位置：电脑用户的 GPlayerProMax 配置目录。服务由桌面快捷方式和登录自启任务负责启动。</div>
                <script>
                const $=id=>document.getElementById(id);
                const esc=value=>String(value??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
                let configRequestInFlight=false;
                let hasLoadedConfig=false;
                async function fetchWithTimeout(url,options={},timeoutMs=5000){const controller=new AbortController();const timer=setTimeout(()=>controller.abort(),timeoutMs);try{return await fetch(url,{...options,signal:controller.signal})}finally{clearTimeout(timer)}}
                async function jsonResponse(response){const text=await response.text();let data={};try{data=JSON.parse(text)}catch(_){data={error:text||('HTTP '+response.status)}}if(!response.ok)throw new Error(data.error||('HTTP '+response.status));return data}
                function render(data){
                  $('status').textContent=data.running?'服务运行中':'服务未运行';$('status').className='status'+(data.running?'':' offline');
                  $('addresses').innerHTML=(data.addresses||[]).map(address=>'<a href="'+esc(address.url)+'" target="_blank" rel="noreferrer">'+esc(address.url)+'</a>').join('')||'<span class="muted">未检测到局域网 IPv4 地址</span>';
                  $('roots').innerHTML=(data.roots||[]).map(root=>'<article class="root"><div class="rootTop"><h3>'+esc(root.name)+'</h3><span class="muted">'+(root.available?'可用':'不可用')+'</span></div><code>'+esc(root.path)+'</code><div class="rootActions"><a class="button secondary small" href="'+esc(root.list)+'" target="_blank" rel="noreferrer">查看目录 JSON</a><button class="secondary small" data-action="rename" data-id="'+esc(root.id)+'" data-name="'+esc(root.name)+'">重命名</button><button class="danger small" data-action="remove" data-id="'+esc(root.id)+'">移除</button></div></article>').join('')||'<div class="empty">当前没有共享文件夹。添加目录后手机端才能浏览视频。</div>';
                  hasLoadedConfig=true;$('connectionError').style.display='none';$('lastUpdate').textContent='最近成功读取：'+new Date().toLocaleTimeString();
                }
                $('roots').addEventListener('click',event=>{const button=event.target.closest('button[data-action]');if(!button)return;const id=button.dataset.id||'';if(button.dataset.action==='rename')renameRoot(id,button.dataset.name||'');else if(button.dataset.action==='remove')removeRoot(id)});
                function showConnectionFailure(error){const timedOut=error&&(['AbortError','TimeoutError'].includes(error.name));const detail=timedOut?'电脑服务响应超时（5 秒），请确认服务仍在运行、电脑未休眠且端口 8787 可用。':(error&&error.message?error.message:'网络连接中断');$('status').textContent='连接异常';$('status').className='status offline';$('connectionError').textContent='共享状态读取失败：'+detail+' 可点“立即重试”；如果持续失败，请重新打开桌面快捷方式。';$('connectionError').style.display='block';$('lastUpdate').textContent=hasLoadedConfig?'当前显示的是上一次成功读取的数据。':'尚未成功读取共享目录。';if(!hasLoadedConfig)$('roots').innerHTML='<div class="empty">暂时无法读取共享目录：'+esc(detail)+'<br>服务恢复后会自动重试，也可点击上方“立即重试”。</div>';console.error(error)}
                async function loadConfig(){if(configRequestInFlight)return;configRequestInFlight=true;try{const response=await fetchWithTimeout('/api/config?ts='+Date.now(),{cache:'no-store'},5000);render(await jsonResponse(response))}catch(error){showConnectionFailure(error)}finally{configRequestInFlight=false}}
                async function mutate(values){const button=$('add');if(button)button.disabled=true;try{const response=await fetchWithTimeout('/api/config',{method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded;charset=UTF-8'},body:new URLSearchParams(values)},8000);render(await jsonResponse(response));return true}catch(error){alert((error&&error.name==='AbortError'?'请求超时：':'')+(error.message||'保存失败'));return false}finally{if(button)button.disabled=false}}
                async function addRoot(){const path=$('path').value.trim();const name=$('name').value.trim();if(!path){alert('请填写文件夹路径');return}if(await mutate({action:'add',path:path,name:name})){$('path').value='';$('name').value=''}}
                async function removeRoot(id){if(confirm('确定移除这个共享文件夹吗？不会删除电脑上的原文件。'))await mutate({action:'remove',id:id})}
                async function renameRoot(id,current){const name=prompt('输入新的显示名称',current);if(name&&name.trim()&&name.trim()!==current)await mutate({action:'rename',id:id,name:name.trim()})}
                loadConfig();setInterval(loadConfig,3000);
                </script>
                </main></body></html>
                """.replace("__VERSION__", htmlEscape(SERVER_VERSION))
                .replace("__PORT__", Integer.toString(port));
        sendHtml(exchange, 200, html);
    }

    private void handleHealth(HttpExchange exchange) throws IOException {
        requireGetOrHead(exchange);
        sendJson(exchange, 200, "{\"ok\":true,\"running\":true,\"version\":"
                + jsonString(SERVER_VERSION) + ",\"port\":" + port
                + ",\"service\":\"gplayer-pc\",\"computerName\":" + jsonString(computerName)
                + ",\"computerId\":" + jsonString(computerId == null ? "" : computerId.toString())
                + "}");
    }

    private static UUID loadComputerId(Path file) {
        try {
            Files.createDirectories(file.getParent());
            if (!Files.exists(file)) {
                try {
                    Files.writeString(file, UUID.randomUUID().toString(), StandardOpenOption.CREATE_NEW);
                } catch (java.nio.file.FileAlreadyExistsException ignored) {
                    // A second instance created the ID first.
                }
            }
            return UUID.fromString(Files.readString(file).trim());
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("无法读取电脑标识，仍可用地址连接：" + e.getMessage());
            return null;
        }
    }

    private void handleRoots(HttpExchange exchange) throws IOException {
        requireGetOrHead(exchange);
        StringBuilder json = new StringBuilder("{\"name\":\"GPlayer 电脑视频服务\",\"roots\":[");
        for (int i = 0; i < roots.size(); i++) {
            if (i > 0) json.append(',');
            SharedRoot root = roots.get(i);
            json.append("{\"kind\":\"folder\",\"name\":")
                    .append(jsonString(root.name))
                    .append(",\"path\":")
                    .append(jsonString(root.id))
                    .append(",\"list\":")
                    .append(jsonString(listUrl(root.id)))
                    .append(",\"thumb\":")
                    .append(jsonString(thumbUrl(root.id)))
                    .append('}');
        }
        json.append("]}");
        sendJson(exchange, 200, json.toString());
    }

    private void handleSearch(HttpExchange exchange) throws IOException {
        requireGetOrHead(exchange);
        String query = query(exchange.getRequestURI()).getOrDefault("q", "").trim();
        if (query.isBlank()) {
            sendJson(exchange, 200, "{\"query\":\"\",\"entries\":[]}");
            return;
        }

        int limit = MAX_SEARCH_RESULTS;
        String rawLimit = query(exchange.getRequestURI()).getOrDefault("limit", Integer.toString(MAX_SEARCH_RESULTS));
        try {
            limit = Math.max(1, Math.min(MAX_SEARCH_RESULTS, Integer.parseInt(rawLimit)));
        } catch (NumberFormatException ignored) {
            // Keep the safe default when a client sends an invalid limit.
        }

        String needle = query.toLowerCase(Locale.ROOT);
        final int searchLimit = limit;
        final List<SearchMatch> matches = new ArrayList<>();
        for (SearchDocument document : getSearchIndex().documents) {
            if (matches.size() >= searchLimit) break;
            String searchable = (document.name + " " + document.relativePath).toLowerCase(Locale.ROOT);
            if (searchable.contains(needle)) {
                matches.add(new SearchMatch(document.root, document.path, document.relativePath));
            }
        }
        matches.sort(Comparator
                .comparing((SearchMatch item) -> item.path.getFileName().toString().toLowerCase(Locale.ROOT))
                .thenComparing(item -> item.relativePath.toLowerCase(Locale.ROOT)));
        List<SearchMatch> outputMatches = matches.size() > searchLimit
                ? matches.subList(0, searchLimit)
                : matches;

        StringBuilder json = new StringBuilder("{\"query\":")
                .append(jsonString(query))
                .append(",\"entries\":[");
        for (int i = 0; i < outputMatches.size(); i++) {
            if (i > 0) json.append(',');
            SearchMatch match = outputMatches.get(i);
            String relative = match.root.id + "/" + match.relativePath;
            json.append("{\"kind\":\"video\",\"name\":")
                    .append(jsonString(match.path.getFileName().toString()))
                    .append(",\"path\":").append(jsonString(relative))
                    .append(",\"location\":").append(jsonString(match.root.name + "/" + match.relativePath))
                    .append(",\"size\":").append(safeSize(match.path))
                    .append(",\"modified\":").append(safeModified(match.path))
                    .append(",\"list\":\"\",\"media\":")
                    .append(jsonString(mediaUrl(relative)))
                    .append(",\"thumb\":")
                    .append(jsonString(thumbUrl(relative)))
                    .append('}');
        }
        json.append("]}");
        sendJson(exchange, 200, json.toString());
    }

    private SearchIndex getSearchIndex() {
        String key = searchIndexKey();
        SearchIndex known = searchIndex;
        long now = System.currentTimeMillis();
        if (known != null && known.key.equals(key) && now - known.builtAt < 30_000L) return known;
        synchronized (this) {
            known = searchIndex;
            now = System.currentTimeMillis();
            if (known != null && known.key.equals(key) && now - known.builtAt < 30_000L) return known;
            List<SearchDocument> documents = new ArrayList<>();
            for (SharedRoot root : roots) {
                if (!Files.isDirectory(root.path) || Files.isSymbolicLink(root.path)) continue;
                try (Stream<Path> stream = Files.walk(root.path)) {
                    stream.forEach(file -> {
                        if (Files.isSymbolicLink(file) || !Files.isRegularFile(file)) return;
                        Path fileName = file.getFileName();
                        if (fileName == null) return;
                        String name = fileName.toString();
                        if (name.isBlank() || name.startsWith(".") || !isVideo(name)) return;
                        String relative = root.path.relativize(file).toString().replace('\\', '/');
                        documents.add(new SearchDocument(root, file, relative, name));
                    });
                } catch (IOException | RuntimeException ignored) {
                    // A single inaccessible subfolder should not make other roots unsearchable.
                }
            }
            SearchIndex rebuilt = new SearchIndex(key, now, documents);
            searchIndex = rebuilt;
            return rebuilt;
        }
    }

    private String searchIndexKey() {
        StringBuilder key = new StringBuilder();
        for (SharedRoot root : roots) {
            key.append(root.id).append('\n').append(root.path).append('\n');
        }
        return key.toString();
    }

    private void handleConfig(HttpExchange exchange) throws IOException {
        requireGetOrHead(exchange);
        sendJson(exchange, 200, configJson());
    }

    private void handleConfigMutation(HttpExchange exchange) throws IOException {
        Map<String, String> form = form(readRequestBody(exchange));
        String action = form.getOrDefault("action", "").trim().toLowerCase(Locale.ROOT);
        switch (action) {
            case "add" -> addSharedRoot(form.getOrDefault("path", ""), form.getOrDefault("name", ""));
            case "remove" -> removeSharedRoot(form.getOrDefault("id", ""));
            case "rename" -> renameSharedRoot(form.getOrDefault("id", ""), form.getOrDefault("name", ""));
            case "refresh", "" -> {
                if (action.isBlank()) throw new IllegalArgumentException("缺少 action 参数");
            }
            default -> throw new IllegalArgumentException("不支持的配置操作");
        }
        sendJson(exchange, 200, configJson());
    }

    private String configJson() {
        StringBuilder json = new StringBuilder("{\"running\":true,\"version\":")
                .append(jsonString(SERVER_VERSION))
                .append(",\"port\":").append(port)
                .append(",\"addresses\":[");
        List<String> addresses = localAddresses();
        boolean firstAddress = true;
        for (String address : addresses) {
            if (!firstAddress) json.append(',');
            firstAddress = false;
            json.append("{\"host\":").append(jsonString(address))
                    .append(",\"url\":").append(jsonString("http://" + address + ":" + port + "/"))
                    .append('}');
        }
        json.append("],\"configFile\":").append(jsonString(rootsConfigFile.toString()))
                .append(",\"roots\":[");
        for (int i = 0; i < roots.size(); i++) {
            if (i > 0) json.append(',');
            SharedRoot root = roots.get(i);
            json.append("{\"id\":").append(jsonString(root.id))
                    .append(",\"name\":").append(jsonString(root.name))
                    .append(",\"path\":").append(jsonString(root.path.toString()))
                    .append(",\"available\":").append(Files.isDirectory(root.path))
                    .append(",\"list\":").append(jsonString(listUrl(root.id)))
                    .append(",\"thumb\":").append(jsonString(thumbUrl(root.id)))
                    .append('}');
        }
        return json.append("]}").toString();
    }

    private void addSharedRoot(String rawPath, String rawName) throws IOException {
        if (rawPath == null || rawPath.isBlank()) throw new IllegalArgumentException("文件夹路径不能为空");
        Path path;
        try {
            path = Paths.get(rawPath.trim()).toAbsolutePath().normalize();
        } catch (Exception e) {
            throw new IllegalArgumentException("文件夹路径无效");
        }
        if (!Files.isDirectory(path) || Files.isSymbolicLink(path)) {
            throw new IllegalArgumentException("文件夹不存在或不可访问");
        }
        for (SharedRoot root : roots) {
            if (root.path.equals(path)) throw new IllegalArgumentException("这个文件夹已经共享");
        }
        String name = rawName == null ? "" : rawName.trim();
        if (name.isBlank()) {
            Path fileName = path.getFileName();
            name = fileName == null ? path.toString() : fileName.toString();
        }
        if (name.length() > 120) throw new IllegalArgumentException("显示名称过长");
        roots.add(new SharedRoot(newRootId(), name, path));
        searchIndex = null;
        persistRoots();
    }

    private void removeSharedRoot(String id) throws IOException {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("缺少目录 id");
        boolean removed = roots.removeIf(root -> root.id.equals(id));
        if (!removed) throw new IllegalArgumentException("共享目录不存在");
        searchIndex = null;
        persistRoots();
    }

    private void renameSharedRoot(String id, String rawName) throws IOException {
        String name = rawName == null ? "" : rawName.trim();
        if (id == null || id.isBlank()) throw new IllegalArgumentException("缺少目录 id");
        if (name.isBlank() || name.length() > 120) throw new IllegalArgumentException("显示名称不能为空或过长");
        for (int i = 0; i < roots.size(); i++) {
            SharedRoot root = roots.get(i);
            if (root.id.equals(id)) {
                roots.set(i, new SharedRoot(root.id, name, root.path));
                searchIndex = null;
                persistRoots();
                return;
            }
        }
        throw new IllegalArgumentException("共享目录不存在");
    }

    private String newRootId() {
        String id;
        do {
            id = "root-" + UUID.randomUUID().toString().replace("-", "");
        } while (containsRootId(id));
        return id;
    }

    private boolean containsRootId(String id) {
        for (SharedRoot root : roots) {
            if (root.id.equals(id)) return true;
        }
        return false;
    }

    private void handleList(HttpExchange exchange) throws IOException {
        requireGetOrHead(exchange);
        String relative = requiredQuery(exchange.getRequestURI(), "path");
        SharedLocation location = resolveLocation(relative);
        if (!Files.isDirectory(location.path)) {
            sendError(exchange, 404, "目录不存在");
            return;
        }

        List<Path> children = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(location.path)) {
            for (Path child : stream) {
                if (!Files.isSymbolicLink(child)) children.add(child);
            }
        }
        children.sort(Comparator
                .comparing((Path p) -> !Files.isDirectory(p))
                .thenComparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT)));

        StringBuilder json = new StringBuilder("{\"path\":")
                .append(jsonString(relative))
                .append(",\"name\":")
                .append(jsonString(location.displayName))
                .append(",\"entries\":[");
        boolean first = true;
        for (Path child : children) {
            String name = child.getFileName().toString();
            if (name.startsWith(".") || name.equals("Thumbs.db") || name.equals("desktop.ini")) continue;
            boolean folder = Files.isDirectory(child);
            if (!folder && !isVideo(name)) continue;
            if (!first) json.append(',');
            first = false;
            String childPath = relative.isBlank() ? location.root.id + "/" + name : relative + "/" + name;
            long size = folder ? 0L : safeSize(child);
            long modified = safeModified(child);
            json.append("{\"kind\":\"").append(folder ? "folder" : "video").append("\",\"name\":")
                    .append(jsonString(name))
                    .append(",\"path\":").append(jsonString(childPath))
                    .append(",\"size\":").append(size)
                    .append(",\"modified\":").append(modified)
                    .append(",\"list\":").append(jsonString(folder ? listUrl(childPath) : ""))
                    .append(",\"media\":").append(jsonString(folder ? "" : mediaUrl(childPath)))
                    .append(",\"thumb\":").append(jsonString(thumbUrl(childPath)))
                    .append('}');
        }
        json.append("]}");
        sendJson(exchange, 200, json.toString());
    }

    private void handleMedia(HttpExchange exchange) throws IOException {
        requireGetOrHead(exchange);
        String relative = requiredQuery(exchange.getRequestURI(), "path");
        SharedLocation location = resolveLocation(relative);
        if (!Files.isRegularFile(location.path) || !isVideo(location.path.getFileName().toString())) {
            /*
            sendError(exchange, 404, "视频不存在");
            */
            sendError(exchange, 404, "Video not found");
            return;
        }
        long length = Files.size(location.path);
        Range range = parseRange(exchange.getRequestHeaders().getFirst("Range"), length);
        long start = range == null ? 0L : range.start;
        long end = range == null ? length - 1L : range.end;
        long responseLength = Math.max(0L, end - start + 1L);

        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", contentType(location.path.getFileName().toString()));
        headers.set("Accept-Ranges", "bytes");
        headers.set("Content-Length", Long.toString(responseLength));
        if (range != null) headers.set("Content-Range", "bytes " + start + "-" + end + "/" + length);

        int status = range == null ? 200 : 206;
        if ("HEAD".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(status, -1);
            return;
        }
        exchange.sendResponseHeaders(status, responseLength);
        try (java.nio.channels.FileChannel channel = java.nio.channels.FileChannel.open(location.path, StandardOpenOption.READ);
             OutputStream output = exchange.getResponseBody()) {
            channel.position(start);
            java.nio.ByteBuffer bb = java.nio.ByteBuffer.allocate(64 * 1024);
            long left = responseLength;
            while (left > 0) {
                bb.clear();
                if (left < bb.capacity()) bb.limit((int) left);
                int read = channel.read(bb);
                if (read < 0) break;
                output.write(bb.array(), 0, read);
                left -= read;
            }
        } catch (IOException ignored) {
            // Client closed range connection early during seeking or switching videos.
        }
    }

    private void handleTranscodedMedia(HttpExchange exchange, boolean copyVideoOnlyFixAudio) throws IOException {
        requireGetOrHead(exchange);
        String relative = requiredQuery(exchange.getRequestURI(), "path");
        long startMs = parseStartMs(exchange.getRequestURI());
        SharedLocation location = resolveLocation(relative);
        if (!Files.isRegularFile(location.path) || !isVideo(location.path.getFileName().toString())) {
            sendError(exchange, 404, "Video not found");
            return;
        }
        if (!isFfmpegAvailable()) {
            sendError(exchange, 503, "电脑端没有找到 FFmpeg，请将 ffmpeg.exe 放入 pc-server\\tools 或设置 FFMPEG_PATH");
            return;
        }

        Process process;
        try {
            process = copyVideoOnlyFixAudio
                    ? startAudioCompatProcess(location.path, startMs)
                    : startTranscodeProcess(location.path, startMs);
        } catch (IOException e) {
            ffmpegAvailable = false;
            sendError(exchange, 503, "FFmpeg 启动失败：" + e.getMessage());
            return;
        }

        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", "video/mp4");
        headers.set("Cache-Control", "no-store");
        headers.set("Accept-Ranges", "none");
        headers.set("X-GPlayer-Transcode-Start-Ms", Long.toString(startMs));
        if ("HEAD".equalsIgnoreCase(exchange.getRequestMethod())) {
            process.destroyForcibly();
            exchange.sendResponseHeaders(200, -1);
            return;
        }

        exchange.sendResponseHeaders(200, 0);
        try (InputStream input = process.getInputStream();
             OutputStream output = exchange.getResponseBody()) {
            input.transferTo(output);
            output.flush();
        } catch (IOException ignored) {
            // The phone may cancel a stream while seeking or leaving the player.
        } finally {
            if (process.isAlive()) process.destroy();
            try {
                if (!process.waitFor(10, TimeUnit.SECONDS)) process.destroyForcibly();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                process.destroyForcibly();
            }
        }
    }

    private void handleMediaInfo(HttpExchange exchange) throws IOException {
        requireGetOrHead(exchange);
        String relative = requiredQuery(exchange.getRequestURI(), "path");
        SharedLocation location = resolveLocation(relative);
        if (!Files.isRegularFile(location.path) || !isVideo(location.path.getFileName().toString())) {
            sendError(exchange, 404, "Video not found");
            return;
        }
        long durationMs = probeDurationMs(location.path);
        long size = Files.size(location.path);
        long modified = Files.getLastModifiedTime(location.path).toMillis() / 1000L;
        sendJson(exchange, 200, "{\"durationMs\":" + durationMs
                + ",\"size\":" + size
                + ",\"modified\":" + modified + "}");
    }

    private static long parseStartMs(URI uri) {
        String raw = query(uri).getOrDefault("startMs", "0");
        try {
            return Math.max(0L, Long.parseLong(raw));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("startMs 参数无效");
        }
    }

    /**
     * Remuxes original 4K/HDR/AV1/HEVC video bit-for-bit (`-c:v copy`, 0% video CPU cost) while
     * re-encoding audio to universal Android-compatible 48kHz stereo AAC-LC with gentle audio sync.
     */
    private Process startAudioCompatProcess(Path video, long startMs) throws IOException {
        List<String> command = new ArrayList<>();
        command.add(ffmpegExecutable());
        command.add("-hide_banner");
        command.add("-loglevel");
        command.add("error");
        command.add("-nostdin");
        if (startMs > 0L) {
            command.add("-ss");
            command.add(String.format(Locale.ROOT, "%.3f", startMs / 1000.0));
        }
        command.add("-i");
        command.add(video.toString());
        command.add("-map");
        command.add("0:v:0");
        command.add("-map");
        command.add("0:a:0?");
        command.add("-c:v");
        command.add("copy");
        command.add("-c:a");
        command.add("aac");
        command.add("-b:a");
        command.add("192k");
        command.add("-ar");
        command.add("48000");
        command.add("-ac");
        command.add("2");
        command.add("-af");
        command.add("aresample=async=1:first_pts=0");
        command.add("-avoid_negative_ts");
        command.add("make_zero");
        command.add("-movflags");
        command.add("+frag_keyframe+empty_moov+default_base_moof");
        command.add("-f");
        command.add("mp4");
        command.add("pipe:1");
        return new ProcessBuilder(command)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
    }

    private Process startTranscodeProcess(Path video, long startMs) throws IOException {
        List<String> command = new ArrayList<>();
        command.add(ffmpegExecutable());
        command.add("-hide_banner");
        command.add("-loglevel");
        command.add("error");
        command.add("-nostdin");
        if (startMs > 0L) {
            command.add("-ss");
            command.add(String.format(Locale.ROOT, "%.3f", startMs / 1000.0));
        }
        command.add("-i");
        command.add(video.toString());
        command.add("-map");
        command.add("0:v:0");
        command.add("-map");
        command.add("0:a:0?");
        command.add("-vf");
        command.add("scale=w=min(1920\\,iw):h=-2");
        command.add("-c:v");
        command.add("libx264");
        command.add("-preset");
        command.add("veryfast");
        command.add("-crf");
        command.add("23");
        command.add("-pix_fmt");
        command.add("yuv420p");
        command.add("-c:a");
        command.add("aac");
        command.add("-b:a");
        command.add("128k");
        command.add("-ac");
        command.add("2");
        command.add("-avoid_negative_ts");
        command.add("make_zero");
        command.add("-movflags");
        command.add("+frag_keyframe+empty_moov+default_base_moof");
        command.add("-f");
        command.add("mp4");
        command.add("pipe:1");
        return new ProcessBuilder(command)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
    }

    private long probeDurationMs(Path video) {
        try {
            long size = Files.size(video);
            long modified = Files.getLastModifiedTime(video).toMillis();
            String key = video.toAbsolutePath().normalize().toString();
            DurationProbe cached = durationCache.get(key);
            if (cached != null && cached.size == size && cached.modified == modified) {
                return cached.durationMs;
            }

            Process process = new ProcessBuilder(
                    ffmpegExecutable(), "-hide_banner", "-nostdin", "-i", video.toString()
            ).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            String diagnostics;
            try (InputStream error = process.getErrorStream()) {
                diagnostics = new String(error.readAllBytes(), StandardCharsets.UTF_8);
            }
            if (!process.waitFor(10, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return 0L;
            }
            long durationMs = parseFfmpegDurationMs(diagnostics);
            durationCache.put(key, new DurationProbe(size, modified, durationMs));
            return durationMs;
        } catch (IOException e) {
            ffmpegAvailable = false;
            return 0L;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return 0L;
        }
    }

    private static long parseFfmpegDurationMs(String diagnostics) {
        int marker = diagnostics.indexOf("Duration:");
        if (marker < 0) return 0L;
        int start = marker + "Duration:".length();
        int end = diagnostics.indexOf(',', start);
        if (end < 0) end = diagnostics.indexOf('\n', start);
        if (end < 0) end = diagnostics.length();
        String value = diagnostics.substring(start, end).trim();
        if (value.equalsIgnoreCase("N/A")) return 0L;
        String[] parts = value.split(":");
        if (parts.length != 3) return 0L;
        try {
            double hours = Double.parseDouble(parts[0]);
            double minutes = Double.parseDouble(parts[1]);
            double seconds = Double.parseDouble(parts[2]);
            return Math.max(0L, Math.round((hours * 3600.0 + minutes * 60.0 + seconds) * 1000.0));
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private void handleThumb(HttpExchange exchange) throws IOException {
        requireGetOrHead(exchange);
        String relative = requiredQuery(exchange.getRequestURI(), "path");
        SharedLocation location = resolveLocation(relative);
        Path thumbnailSource = location.path;
        if (!Files.isDirectory(thumbnailSource) && !isVideo(thumbnailSource.getFileName().toString())) {
            sendError(exchange, 404, "视频不存在");
            return;
        }
        byte[] image = Files.isDirectory(thumbnailSource)
                ? createDirectoryThumbnail(thumbnailSource)
                : createOrLoadThumbnail(thumbnailSource);
        if (image == null || image.length == 0) {
            sendError(exchange, 404, "暂时无法生成缩略图；常见 H.264/MP4 会自动处理，其他格式可安装 ffmpeg");
            return;
        }
        exchange.getResponseHeaders().set("Content-Type", "image/jpeg");
        exchange.getResponseHeaders().set("Cache-Control", "public, max-age=86400");
        if ("HEAD".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(200, -1);
            return;
        }
        exchange.sendResponseHeaders(200, image.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(image);
        }
    }

    private void handleThumbAt(HttpExchange exchange) throws IOException {
        requireGetOrHead(exchange);
        String relative = requiredQuery(exchange.getRequestURI(), "path");
        String rawTimeMs = query(exchange.getRequestURI()).getOrDefault("timeMs", "0");
        long timeMs;
        try {
            timeMs = Math.max(0L, Long.parseLong(rawTimeMs));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("timeMs 参数无效");
        }
        SharedLocation location = resolveLocation(relative);
        if (!Files.isRegularFile(location.path) || !isVideo(location.path.getFileName().toString())) {
            sendError(exchange, 404, "Video not found");
            return;
        }
        if (!isFfmpegAvailable()) {
            sendError(exchange, 503, "FFmpeg 不可用");
            return;
        }
        if ("HEAD".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.getResponseHeaders().set("Content-Type", "image/jpeg");
            exchange.sendResponseHeaders(200, -1);
            return;
        }

        byte[] image = createFfmpegThumbnailAt(location.path, timeMs);
        if (image == null || image.length == 0) {
            sendError(exchange, 404, "当前时间点暂时无法生成缩略图");
            return;
        }
        exchange.getResponseHeaders().set("Content-Type", "image/jpeg");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(200, image.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(image);
        }
    }

    private void handleAiSubCapabilities(HttpExchange exchange) throws IOException {
        requireGetOrHead(exchange);
        boolean ffmpeg = isFfmpegAvailable();
        boolean worker = isAiWorkerAvailable();
        sendJson(exchange, 200, "{\"ffmpegAvailable\":" + ffmpeg
                + ",\"aiWorkerAvailable\":" + worker
                + ",\"languages\":[\"auto\",\"zh\",\"en\",\"ja\"]"
                + ",\"version\":" + jsonString(SERVER_VERSION) + "}");
    }

    private void handleAiSubAudioChunk(HttpExchange exchange) throws IOException {
        requireGetOrHead(exchange);
        Map<String, String> params = query(exchange.getRequestURI());
        String relative = requiredQuery(exchange.getRequestURI(), "path");
        long startMs = parseLongParam(params.get("startMs"), 0L, 0L, 48L * 3600L * 1000L);
        long durationMs = parseLongParam(params.get("durationMs"), 20_000L, 2_000L, 35_000L);
        SharedLocation location = resolveLocation(relative);
        if (!Files.isRegularFile(location.path) || !isVideo(location.path.getFileName().toString())) {
            sendError(exchange, 404, "Video not found");
            return;
        }
        if (!isFfmpegAvailable()) {
            sendError(exchange, 503, "FFmpeg 不可用");
            return;
        }
        if ("HEAD".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.getResponseHeaders().set("Content-Type", "application/octet-stream");
            exchange.sendResponseHeaders(200, -1);
            return;
        }
        byte[] pcm = extractPcm16LeWindow(location.path, startMs, durationMs);
        if (pcm == null || pcm.length == 0) {
            sendError(exchange, 204, "当前时间窗无音频");
            return;
        }
        exchange.getResponseHeaders().set("Content-Type", "application/octet-stream");
        exchange.getResponseHeaders().set("X-Audio-Sample-Rate", "16000");
        exchange.getResponseHeaders().set("X-Audio-Channels", "1");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(200, pcm.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(pcm);
        }
    }

    private void handleAiSubWindow(HttpExchange exchange) throws IOException {
        requireGetOrHead(exchange);
        if (!isAiWorkerAvailable()) {
            sendError(exchange, 503, "电脑端未安装 AI 字幕加速引擎（ai_subtitle_worker.py）");
            return;
        }
        Map<String, String> params = query(exchange.getRequestURI());
        String relative = requiredQuery(exchange.getRequestURI(), "path");
        long startMs = parseLongParam(params.get("startMs"), 0L, 0L, 48L * 3600L * 1000L);
        long durationMs = parseLongParam(params.get("durationMs"), 20_000L, 2_000L, 35_000L);
        String lang = sanitizeLangCode(params.get("lang"), "auto");
        String targetLang = sanitizeLangCode(params.get("targetLang"), "zh");
        SharedLocation location = resolveLocation(relative);
        if (!Files.isRegularFile(location.path) || !isVideo(location.path.getFileName().toString())) {
            sendError(exchange, 404, "Video not found");
            return;
        }
        byte[] pcm = extractPcm16LeWindow(location.path, startMs, durationMs);
        if (pcm == null || pcm.length < 3200) {
            sendJson(exchange, 200, "{\"cues\":[]}");
            return;
        }
        String resultJson = runAiWorkerOnPcm(pcm, startMs, lang, targetLang);
        if (resultJson == null) {
            sendError(exchange, 503, "电脑端 AI 字幕进程返回失败");
            return;
        }
        sendJson(exchange, 200, resultJson);
    }

    private void handleAiSubTranscribePcm(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendError(exchange, 405, "只支持 POST");
            return;
        }
        if (!isAiWorkerAvailable()) {
            sendError(exchange, 503, "电脑端未安装 AI 字幕加速引擎");
            return;
        }
        Map<String, String> params = query(exchange.getRequestURI());
        long startMs = parseLongParam(params.get("startMs"), 0L, 0L, 48L * 3600L * 1000L);
        String lang = sanitizeLangCode(params.get("lang"), "auto");
        String targetLang = sanitizeLangCode(params.get("targetLang"), "zh");
        byte[] pcm;
        try (InputStream in = exchange.getRequestBody()) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream(640 * 1024);
            byte[] chunk = new byte[16 * 1024];
            int read;
            while ((read = in.read(chunk)) != -1) {
                buffer.write(chunk, 0, read);
                if (buffer.size() > 3 * 1024 * 1024) {
                    sendError(exchange, 413, "PCM 音频块过大");
                    return;
                }
            }
            pcm = buffer.toByteArray();
        }
        if (pcm.length < 3200) {
            sendJson(exchange, 200, "{\"cues\":[]}");
            return;
        }
        String resultJson = runAiWorkerOnPcm(pcm, startMs, lang, targetLang);
        if (resultJson == null) {
            sendError(exchange, 503, "电脑端 AI 字幕进程返回失败");
            return;
        }
        sendJson(exchange, 200, resultJson);
    }

    private byte[] extractPcm16LeWindow(Path video, long startMs, long durationMs) {
        Process process = null;
        try {
            List<String> command = new ArrayList<>();
            command.add(ffmpegExecutable());
            command.add("-hide_banner");
            command.add("-loglevel");
            command.add("error");
            command.add("-nostdin");
            command.add("-ss");
            command.add(String.format(Locale.ROOT, "%.3f", Math.max(0.0, startMs / 1000.0)));
            command.add("-t");
            command.add(String.format(Locale.ROOT, "%.3f", Math.max(1.0, durationMs / 1000.0)));
            command.add("-i");
            command.add(video.toString());
            command.add("-vn");
            command.add("-sn");
            command.add("-dn");
            command.add("-ac");
            command.add("1");
            command.add("-ar");
            command.add("16000");
            command.add("-f");
            command.add("s16le");
            command.add("pipe:1");

            process = new ProcessBuilder(command)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            ByteArrayOutputStream output = new ByteArrayOutputStream(640 * 1024);
            byte[] buffer = new byte[16 * 1024];
            try (InputStream in = process.getInputStream()) {
                int read;
                while ((read = in.read(buffer)) != -1) {
                    output.write(buffer, 0, read);
                    if (output.size() > 2 * 1024 * 1024) break;
                }
            }
            boolean finished = process.waitFor(12, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                return null;
            }
            return output.toByteArray();
        } catch (Exception e) {
            return null;
        } finally {
            if (process != null) process.destroyForcibly();
        }
    }

    private String runAiWorkerOnPcm(byte[] pcm, long startMs, String lang, String targetLang) {
        String daemonJson = callWarmAiDaemon(pcm, startMs, lang, targetLang);
        if (daemonJson != null) return daemonJson;

        Path worker = findAiWorkerScript();
        if (worker == null) return null;
        Path tempPcm = null;
        Process process = null;
        try {
            tempPcm = Files.createTempFile("gplayer-ai-sub-", ".pcm");
            Files.write(tempPcm, pcm);
            List<String> command = List.of(
                    pythonExecutable(),
                    worker.toString(),
                    "--pcm", tempPcm.toString(),
                    "--start-ms", Long.toString(startMs),
                    "--lang", lang,
                    "--target-lang", targetLang
            );
            process = new ProcessBuilder(command)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            String stdout;
            try (InputStream in = process.getInputStream()) {
                stdout = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
            }
            boolean finished = process.waitFor(38, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                return null;
            }
            if (process.exitValue() != 0 || !stdout.startsWith("{")) return null;
            return stdout;
        } catch (Exception e) {
            return null;
        } finally {
            if (process != null) process.destroyForcibly();
            if (tempPcm != null) {
                try { Files.deleteIfExists(tempPcm); } catch (IOException ignored) {}
            }
        }
    }

    private boolean isWarmAiDaemonAlive() {
        java.net.HttpURLConnection conn = null;
        try {
            URI uri = URI.create("http://127.0.0.1:8788/health");
            conn = (java.net.HttpURLConnection) uri.toURL().openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(400);
            conn.setReadTimeout(800);
            return conn.getResponseCode() == 200;
        } catch (Exception ignored) {
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private String callWarmAiDaemon(byte[] pcm, long startMs, String lang, String targetLang) {
        java.net.HttpURLConnection conn = null;
        try {
            URI uri = URI.create("http://127.0.0.1:8788/transcribe-pcm?startMs=" + startMs
                    + "&lang=" + encode(lang) + "&targetLang=" + encode(targetLang));
            conn = (java.net.HttpURLConnection) uri.toURL().openConnection();
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setConnectTimeout(800);
            conn.setReadTimeout(38_000);
            conn.setFixedLengthStreamingMode(pcm.length);
            conn.setRequestProperty("Content-Type", "application/octet-stream");
            try (OutputStream os = conn.getOutputStream()) {
                os.write(pcm);
            }
            if (conn.getResponseCode() != 200) return null;
            try (InputStream in = conn.getInputStream()) {
                String body = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
                return body.startsWith("{") ? body : null;
            }
        } catch (Exception ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private boolean isAiWorkerAvailable() {
        if (isWarmAiDaemonAlive()) {
            aiWorkerAvailable = true;
            aiWorkerProbedAtMs = System.currentTimeMillis();
            return true;
        }
        long now = System.currentTimeMillis();
        Boolean cached = aiWorkerAvailable;
        if (cached != null && now - aiWorkerProbedAtMs < 30_000L) return cached;
        Path worker = findAiWorkerScript();
        if (worker == null) {
            aiWorkerAvailable = false;
            aiWorkerProbedAtMs = now;
            return false;
        }
        try {
            Process process = new ProcessBuilder(pythonExecutable(), worker.toString(), "--check")
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .start();
            boolean finished = process.waitFor(5, TimeUnit.SECONDS);
            if (!finished) process.destroyForcibly();
            aiWorkerAvailable = finished && process.exitValue() == 0;
        } catch (Exception e) {
            aiWorkerAvailable = false;
        }
        aiWorkerProbedAtMs = now;
        return aiWorkerAvailable;
    }

    private static Path findAiWorkerScript() {
        String configured = System.getenv("GPLAYER_AI_WORKER");
        if (configured != null && !configured.isBlank() && Files.isRegularFile(Paths.get(configured))) {
            return Paths.get(configured).toAbsolutePath().normalize();
        }
        List<Path> candidates = new ArrayList<>();
        candidates.add(Paths.get("ai_subtitle_worker.py"));
        candidates.add(Paths.get("pc-server", "ai_subtitle_worker.py"));
        candidates.add(Paths.get(System.getProperty("user.dir", "."), "ai_subtitle_worker.py"));
        candidates.add(Paths.get(System.getProperty("user.dir", "."), "pc-server", "ai_subtitle_worker.py"));
        try {
            Path jarPath = Paths.get(GPlayerPcServer.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            Path cur = jarPath.getParent();
            for (int depth = 0; depth < 6 && cur != null; depth++) {
                candidates.add(cur.resolve("ai_subtitle_worker.py"));
                candidates.add(cur.resolve("pc-server").resolve("ai_subtitle_worker.py"));
                cur = cur.getParent();
            }
        } catch (Exception ignored) {}
        for (Path p : candidates) {
            if (Files.isRegularFile(p)) return p.toAbsolutePath().normalize();
        }
        return null;
    }

    private static String pythonExecutable() {
        String configured = System.getenv("GPLAYER_PYTHON");
        if (configured != null && !configured.isBlank() && Files.isRegularFile(Paths.get(configured))) {
            return configured;
        }
        List<Path> candidates = new ArrayList<>();
        candidates.add(Paths.get("pc-server", ".ai-venv", "Scripts", "python.exe"));
        candidates.add(Paths.get(".ai-venv", "Scripts", "python.exe"));
        Path worker = findAiWorkerScript();
        if (worker != null && worker.getParent() != null) {
            candidates.add(worker.getParent().resolve(".ai-venv").resolve("Scripts").resolve("python.exe"));
        }
        for (Path p : candidates) {
            if (Files.isRegularFile(p)) return p.toAbsolutePath().normalize().toString();
        }
        return "python";
    }

    private static long parseLongParam(String raw, long defaultVal, long min, long max) {
        if (raw == null || raw.isBlank()) return defaultVal;
        try {
            return Math.max(min, Math.min(max, Long.parseLong(raw.trim())));
        } catch (NumberFormatException e) {
            return defaultVal;
        }
    }

    private static String sanitizeLangCode(String raw, String fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String clean = raw.trim().toLowerCase(Locale.ROOT);
        return switch (clean) {
            case "auto", "zh", "en", "ja", "off" -> clean;
            default -> fallback;
        };
    }

    private byte[] createFfmpegThumbnailAt(Path video, long timeMs) {
        double seconds = Math.max(0L, timeMs) / 1000.0;
        byte[] image = createFfmpegFrame(video, seconds, false);
        return image != null ? image : createFfmpegFrame(video, seconds, true);
    }

    private byte[] createOrLoadThumbnail(Path video) {
        Path cacheFile = thumbnailCacheFile(video);
        if (cacheFile != null) {
            try {
                if (Files.isRegularFile(cacheFile) && Files.size(cacheFile) > 0) {
                    return Files.readAllBytes(cacheFile);
                }
            } catch (IOException ignored) {}
        }

        byte[] image = createJcodecThumbnail(video);
        if (image == null && isFfmpegAvailable()) {
            try {
                image = createFfmpegThumbnail(video);
            } catch (IOException ignored) {
                image = null;
            }
        }
        if (image != null && image.length > 0 && cacheFile != null) {
            try {
                Files.createDirectories(thumbnailCacheDir);
                Files.write(cacheFile, image, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
            } catch (IOException ignored) {}
        }
        return image;
    }

    private byte[] createDirectoryThumbnail(Path directory) {
        for (Path candidate : findVideoCandidates(directory, 4, 16)) {
            byte[] image = createOrLoadThumbnail(candidate);
            if (image != null && image.length > 0) return image;
        }
        return null;
    }

    private byte[] createJcodecThumbnail(Path video) {
        String lower = video.getFileName().toString().toLowerCase(Locale.ROOT);
        if (!(lower.endsWith(".mp4") || lower.endsWith(".mov") || lower.endsWith(".m4v"))) return null;
        try (SeekableByteChannel channel = NIOUtils.readableChannel(video.toFile())) {
            FrameGrab grab = FrameGrab.createFrameGrab(channel);
            grab.seekToSecondPrecise(1.0);
            Picture picture = grab.getNativeFrame();
            if (picture == null) return null;
            return encodeJpeg(AWTUtil.toBufferedImage(picture));
        } catch (Throwable ignored) {
            return null;
        }
    }

    private byte[] encodeJpeg(BufferedImage source) throws IOException {
        int maxWidth = 640;
        int width = Math.min(maxWidth, source.getWidth());
        int height = Math.max(1, (int) Math.round(source.getHeight() * (width / (double) source.getWidth())));
        BufferedImage target = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = target.createGraphics();
        try {
            graphics.drawImage(source, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream(64 * 1024);
        ImageIO.write(target, "jpg", output);
        if (target != source) target.flush();
        return output.toByteArray();
    }

    private byte[] createFfmpegThumbnail(Path video) throws IOException {
        // A one-second seek fails for short clips and for some WMV/HEVC files.
        // Try a fast seek first, then decode from the beginning at two safe time points.
        for (double seconds : new double[]{0.8, 0.0}) {
            byte[] image = createFfmpegFrame(video, seconds, false);
            if (image == null) image = createFfmpegFrame(video, seconds, true);
            if (image != null && image.length > 0) return image;
        }
        return null;
    }

    private byte[] createFfmpegFrame(Path video, double seconds, boolean accurateSeek) {
        Process process = null;
        try {
            List<String> command = new ArrayList<>();
            command.add(ffmpegExecutable());
            command.add("-hide_banner");
            command.add("-loglevel");
            command.add("error");
            command.add("-nostdin");
            command.add("-threads");
            command.add("1");
            if (!accurateSeek) {
                command.add("-ss");
                command.add(String.format(Locale.ROOT, "%.3f", Math.max(0.0, seconds)));
            }
            command.add("-i");
            command.add(video.toString());
            if (accurateSeek) {
                command.add("-ss");
                command.add(String.format(Locale.ROOT, "%.3f", Math.max(0.0, seconds)));
            }
            command.add("-map");
            command.add("0:v:0");
            command.add("-frames:v");
            command.add("1");
            command.add("-an");
            command.add("-vf");
            command.add("scale=640:-2");
            command.add("-q:v");
            command.add("5");
            command.add("-f");
            command.add("image2pipe");
            command.add("-vcodec");
            command.add("mjpeg");
            command.add("pipe:1");
            process = new ProcessBuilder(command)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            byte[] data = process.getInputStream().readNBytes(4 * 1024 * 1024);
            if (!process.waitFor(20, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return null;
            }
            return process.exitValue() == 0 && data.length > 0 ? data : null;
        } catch (IOException e) {
            ffmpegAvailable = false;
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            if (process != null) process.destroyForcibly();
            return null;
        } finally {
            if (process != null) process.destroy();
        }
    }

    private Path resolveThumbnailCacheDir() {
        String localAppData = System.getenv("LOCALAPPDATA");
        Path base = localAppData == null || localAppData.isBlank()
                ? Paths.get(System.getProperty("user.home", "."), ".gplayer")
                : Paths.get(localAppData);
        return base.resolve("GPlayerProMax").resolve("thumbnails");
    }

    private Path thumbnailCacheFile(Path video) {
        try {
            String identity = video.toAbsolutePath().normalize()
                    + "|" + Files.size(video)
                    + "|" + Files.getLastModifiedTime(video).toMillis();
            return thumbnailCacheDir.resolve(sha256(identity) + ".jpg");
        } catch (IOException e) {
            return null;
        }
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(digest.length * 2);
            for (byte item : digest) result.append(String.format(Locale.ROOT, "%02x", item));
            return result.toString();
        } catch (Exception e) {
            return Integer.toHexString(value.hashCode());
        }
    }

    private static List<Path> findVideoCandidates(Path directory, int depth, int limit) {
        List<Path> result = new ArrayList<>();
        collectVideoCandidates(directory, depth, limit, result);
        return result;
    }

    private static void collectVideoCandidates(Path directory, int depth, int limit, List<Path> result) {
        if (depth < 0 || result.size() >= limit || !Files.isDirectory(directory)) return;
        List<Path> children = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory)) {
            for (Path child : stream) {
                String name = child.getFileName().toString();
                if (name.startsWith(".") || name.equals("Thumbs.db") || name.equals("desktop.ini")) continue;
                if (!Files.isSymbolicLink(child)) children.add(child);
            }
        } catch (IOException e) {
            return;
        }
        children.sort(Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT)));
        for (Path child : children) {
            if (result.size() >= limit) return;
            if (Files.isRegularFile(child) && isVideo(child.getFileName().toString())) result.add(child);
        }
        if (depth == 0) return;
        for (Path child : children) {
            if (result.size() >= limit) return;
            if (Files.isDirectory(child)) collectVideoCandidates(child, depth - 1, limit, result);
        }
    }

    private boolean isFfmpegAvailable() {
        Boolean known = ffmpegAvailable;
        if (known != null) return known;
        String ffmpeg = ffmpegExecutable();
        try {
            Process process = new ProcessBuilder(ffmpeg, "-version")
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .start();
            boolean finished = process.waitFor(3, TimeUnit.SECONDS);
            if (!finished) process.destroyForcibly();
            ffmpegAvailable = finished && process.exitValue() == 0;
        } catch (Exception e) {
            ffmpegAvailable = false;
        }
        return ffmpegAvailable;
    }

    private static String ffmpegExecutable() {
        String configured = System.getenv("FFMPEG_PATH");
        if (configured != null && !configured.isBlank() && Files.isRegularFile(Paths.get(configured))) {
            return configured;
        }
        String localAppData = System.getenv("LOCALAPPDATA");
        List<Path> candidates = new ArrayList<>();
        candidates.add(Paths.get("pc-server", "tools", "ffmpeg.exe"));
        candidates.add(Paths.get(System.getProperty("user.dir", "."), "pc-server", "tools", "ffmpeg.exe"));
        if (localAppData != null && !localAppData.isBlank()) {
            candidates.add(Paths.get(localAppData, "ffmpeg-portable", "bin", "ffmpeg.exe"));
        }
        for (Path candidate : candidates) {
            if (Files.isRegularFile(candidate)) return candidate.toAbsolutePath().normalize().toString();
        }
        return configured == null || configured.isBlank() ? "ffmpeg" : configured;
    }

    private SharedLocation resolveLocation(String rawPath) {
        // requiredQuery() already URL-decodes once. Decoding again converts a
        // literal '+' back into a space and breaks perfectly valid filenames.
        String decoded = rawPath.replace('\\', '/');
        while (decoded.startsWith("/")) decoded = decoded.substring(1);
        if (decoded.isBlank()) throw new IllegalArgumentException("缺少 path 参数");
        String[] pieces = decoded.split("/", -1);
        if (pieces.length == 0) throw new IllegalArgumentException("路径错误");
        SharedRoot root = roots.stream()
                .filter(item -> item.id.equals(pieces[0]))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("未知目录"));
        Path candidate = root.path;
        for (int i = 1; i < pieces.length; i++) {
            if (pieces[i].isBlank() || pieces[i].equals(".") || pieces[i].equals("..")) {
                if (pieces[i].equals("..")) throw new SecurityException("路径越界");
                continue;
            }
            candidate = resolveChild(candidate, pieces[i]);
        }
        Path normalizedRoot = root.path.toAbsolutePath().normalize();
        Path normalizedCandidate = candidate.toAbsolutePath().normalize();
        if (!normalizedCandidate.startsWith(normalizedRoot)) throw new SecurityException("路径越界");
        String displayName = normalizedCandidate.equals(normalizedRoot)
                ? root.name
                : normalizedCandidate.getFileName().toString();
        return new SharedLocation(root, normalizedCandidate, displayName);
    }

    private static Path resolveChild(Path parent, String requestedName) {
        Path exact = parent.resolve(requestedName);
        if (Files.exists(exact)) return exact;

        // Some clients and proxies turn a literal '+' in a URL query into a space.
        // Match the actual Windows directory entry before reporting a false 404/500.
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(parent)) {
            for (Path child : stream) {
                String actual = child.getFileName().toString();
                if (actual.equals(requestedName)
                        || actual.equalsIgnoreCase(requestedName)
                        || actual.replace('+', ' ').equals(requestedName)
                        || actual.replace('+', ' ').equalsIgnoreCase(requestedName)) {
                    return child;
                }
            }
        } catch (IOException ignored) {
            // The caller will validate the final path and return a normal 404.
        }
        return exact;
    }

    private String listUrl(String path) {
        return API_LIST + "?path=" + encode(path);
    }

    private String mediaUrl(String path) {
        return MEDIA + "?path=" + encode(path);
    }

    private String thumbUrl(String path) {
        return THUMB + "?path=" + encode(path);
    }

    private static String requiredQuery(URI uri, String key) {
        String value = query(uri).get(key);
        if (value == null || value.isBlank()) throw new IllegalArgumentException("缺少 " + key + " 参数");
        return value;
    }

    private static Map<String, String> query(URI uri) {
        Map<String, String> result = new HashMap<>();
        String raw = uri.getRawQuery();
        if (raw == null) return result;
        for (String part : raw.split("&")) {
            int index = part.indexOf('=');
            String key = index >= 0 ? part.substring(0, index) : part;
            String value = index >= 0 ? part.substring(index + 1) : "";
            result.put(decode(key), decode(value));
        }
        return result;
    }

    private static String readRequestBody(HttpExchange exchange) throws IOException {
        try (InputStream input = exchange.getRequestBody()) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static Map<String, String> form(String body) {
        Map<String, String> result = new HashMap<>();
        if (body == null || body.isBlank()) return result;
        for (String part : body.split("&")) {
            if (part.isBlank()) continue;
            int index = part.indexOf('=');
            String key = index >= 0 ? part.substring(0, index) : part;
            String value = index >= 0 ? part.substring(index + 1) : "";
            result.put(decode(key), decode(value));
        }
        return result;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    private static void requireGetOrHead(HttpExchange exchange) {
        String method = exchange.getRequestMethod();
        if (!"GET".equalsIgnoreCase(method) && !"HEAD".equalsIgnoreCase(method)) {
            throw new IllegalArgumentException("只支持 GET");
        }
    }

    private static void addCorsHeaders(Headers headers) {
        headers.set("Access-Control-Allow-Origin", "*");
        headers.set("Access-Control-Allow-Methods", "GET, HEAD, POST, OPTIONS");
        headers.set("Access-Control-Allow-Headers", "Range, Content-Type");
    }

    private static void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        byte[] data = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        if ("HEAD".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(status, -1);
            return;
        }
        exchange.sendResponseHeaders(status, data.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(data);
        }
    }

    private static void sendHtml(HttpExchange exchange, int status, String body) throws IOException {
        byte[] data = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        if ("HEAD".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(status, -1);
            return;
        }
        exchange.sendResponseHeaders(status, data.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(data);
        }
    }

    private static void sendError(HttpExchange exchange, int status, String message) throws IOException {
        sendJson(exchange, status, "{\"error\":" + jsonString(message) + "}");
    }

    private static String jsonString(String value) {
        StringBuilder result = new StringBuilder("\"");
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '\\' -> result.append("\\\\");
                case '"' -> result.append("\\\"");
                case '\n' -> result.append("\\n");
                case '\r' -> result.append("\\r");
                case '\t' -> result.append("\\t");
                default -> {
                    if (c < 0x20) result.append(String.format("\\u%04x", (int) c));
                    else result.append(c);
                }
            }
        }
        return result.append('"').toString();
    }

    private static String htmlEscape(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private static boolean isVideo(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return VIDEO_EXTENSIONS.stream().anyMatch(lower::endsWith);
    }

    private static String contentType(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".mp4")) return "video/mp4";
        if (lower.endsWith(".mkv")) return "video/x-matroska";
        if (lower.endsWith(".webm")) return "video/webm";
        if (lower.endsWith(".mov")) return "video/quicktime";
        if (lower.endsWith(".m4v")) return "video/x-m4v";
        if (lower.endsWith(".m3u8")) return "application/vnd.apple.mpegurl";
        if (lower.endsWith(".ts") || lower.endsWith(".m2ts") || lower.endsWith(".mts")) return "video/mp2t";
        if (lower.endsWith(".avi")) return "video/x-msvideo";
        if (lower.endsWith(".flv")) return "video/x-flv";
        if (lower.endsWith(".wmv")) return "video/x-ms-wmv";
        if (lower.endsWith(".asf")) return "video/x-ms-asf";
        if (lower.endsWith(".3gp") || lower.endsWith(".3g2")) return "video/3gpp";
        if (lower.endsWith(".mpg") || lower.endsWith(".mpeg") || lower.endsWith(".mpe")) return "video/mpeg";
        if (lower.endsWith(".ogv")) return "video/ogg";
        if (lower.endsWith(".vob")) return "video/dvd";
        if (lower.endsWith(".rm") || lower.endsWith(".rmvb")) return "application/vnd.rn-realmedia";
        if (lower.endsWith(".mxf")) return "application/mxf";
        return "application/octet-stream";
    }

    private static long safeSize(Path path) {
        try { return Files.size(path); } catch (IOException e) { return 0L; }
    }

    private static long safeModified(Path path) {
        try { return Files.getLastModifiedTime(path).toInstant().getEpochSecond(); }
        catch (IOException e) { return 0L; }
    }

    private static void skipFully(InputStream input, long count) throws IOException {
        long left = count;
        while (left > 0) {
            long skipped = input.skip(left);
            if (skipped > 0) left -= skipped;
            else if (input.read() < 0) break;
            else left--;
        }
    }

    private static void copyExactly(InputStream input, OutputStream output, long count) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        long left = count;
        while (left > 0) {
            int read = input.read(buffer, 0, (int) Math.min(buffer.length, left));
            if (read < 0) break;
            output.write(buffer, 0, read);
            left -= read;
        }
    }

    private static Range parseRange(String header, long length) {
        if (header == null || header.isBlank()) return null;
        if (!header.startsWith("bytes=") || header.contains(",")) throw new IllegalArgumentException("不支持这种 Range 请求");
        String value = header.substring("bytes=".length()).trim();
        int dash = value.indexOf('-');
        if (dash < 0) throw new IllegalArgumentException("Range 参数错误");
        try {
            long start = value.substring(0, dash).isBlank() ? 0L : Long.parseLong(value.substring(0, dash));
            long end = value.substring(dash + 1).isBlank() ? length - 1L : Long.parseLong(value.substring(dash + 1));
            if (start < 0 || start >= length || end < start) throw new IllegalArgumentException("Range 超出文件范围");
            return new Range(start, Math.min(end, length - 1L));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Range 参数错误");
        }
    }

    private static List<String> localAddresses() {
        List<String> addresses = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface network = interfaces.nextElement();
                if (!network.isUp() || network.isLoopback()) continue;
                Enumeration<InetAddress> inetAddresses = network.getInetAddresses();
                while (inetAddresses.hasMoreElements()) {
                    InetAddress address = inetAddresses.nextElement();
                    if (address instanceof Inet4Address && !address.isLoopbackAddress()) {
                        String host = address.getHostAddress();
                        // 198.18.0.0/15 is commonly a Clash/VPN test network,
                        // not an address a phone on the home Wi-Fi can reach.
                        if (!host.startsWith("198.18.") && !host.startsWith("198.19.")
                                && !host.startsWith("169.254.")) {
                            addresses.add(host);
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        if (addresses.isEmpty()) {
            try { addresses.add(InetAddress.getLocalHost().getHostAddress()); }
            catch (Exception ignored) {}
        }
        return addresses;
    }

    private static Path defaultRootsConfigFile() {
        String localAppData = System.getenv("LOCALAPPDATA");
        Path base = localAppData == null || localAppData.isBlank()
                ? Paths.get(System.getProperty("user.home", "."), "AppData", "Local")
                : Paths.get(localAppData);
        return base.resolve("GPlayerProMax").resolve("shared-roots.properties");
    }

    private static List<SharedRoot> loadRoots(Config config) {
        List<SharedRoot> defaults = new ArrayList<>();
        defaults.add(new SharedRoot("videos", "我的视频", config.aiRoot));
        defaults.add(new SharedRoot("downloads", "下载目录", config.freeRoot));
        if (config.overrideRoots) return defaults;
        if (!Files.isRegularFile(config.rootsConfigFile)) {
            // On a newly installed computer the original machine's F: example paths may not
            // exist. Start with only valid folders so the management page is ready for the
            // user to add directories from this computer instead of showing broken defaults.
            return defaults.stream().filter(root -> Files.isDirectory(root.path)).toList();
        }

        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(config.rootsConfigFile, StandardOpenOption.READ)) {
            properties.load(input);
        } catch (Exception ignored) {
            return defaults;
        }

        int count;
        try {
            count = Integer.parseInt(properties.getProperty("root.count", "-1"));
        } catch (NumberFormatException e) {
            return defaults;
        }
        if (count < 0) return defaults;

        List<SharedRoot> loaded = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String id = properties.getProperty("root." + i + ".id", "").trim();
            String rawName = properties.getProperty("root." + i + ".name", "").trim();
            String rawPath = properties.getProperty("root." + i + ".path", "").trim();
            if (id.isBlank() || rawPath.isBlank() || !id.matches("[A-Za-z0-9_-]+")) continue;
            try {
                Path path = Paths.get(rawPath).toAbsolutePath().normalize();
                if (loaded.stream().anyMatch(root -> root.id.equals(id) || root.path.equals(path))) continue;
                String name = rawName;
                if (name.isBlank()) {
                    Path fileName = path.getFileName();
                    name = fileName == null ? path.toString() : fileName.toString();
                }
                loaded.add(new SharedRoot(id, name, path));
            } catch (Exception ignored) {
                // Ignore one malformed entry and keep the rest of the configuration.
            }
        }
        // A saved count of zero is intentional: the user may remove every root.
        // If a non-empty configuration was entirely malformed, keep a usable default.
        return count > 0 && loaded.isEmpty() ? defaults : loaded;
    }

    private void persistRoots() throws IOException {
        Path parent = rootsConfigFile.getParent();
        if (parent != null) Files.createDirectories(parent);
        Properties properties = new Properties();
        properties.setProperty("root.count", Integer.toString(roots.size()));
        for (int i = 0; i < roots.size(); i++) {
            SharedRoot root = roots.get(i);
            properties.setProperty("root." + i + ".id", root.id);
            properties.setProperty("root." + i + ".name", root.name);
            properties.setProperty("root." + i + ".path", root.path.toString());
        }

        Path temporary = rootsConfigFile.resolveSibling(rootsConfigFile.getFileName() + ".tmp");
        try {
            try (OutputStream output = Files.newOutputStream(temporary,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
                properties.store(output, "GPlayer Pro Max shared folders");
            }
            try {
                Files.move(temporary, rootsConfigFile,
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, rootsConfigFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private record SharedRoot(String id, String name, Path path) {}

    private record DurationProbe(long size, long modified, long durationMs) {}

    private record SearchDocument(SharedRoot root, Path path, String relativePath, String name) {}

    private record SearchMatch(SharedRoot root, Path path, String relativePath) {}

    private record SearchIndex(String key, long builtAt, List<SearchDocument> documents) {}

    private record SharedLocation(SharedRoot root, Path path, String displayName) {}

    private record Range(long start, long end) {}

    private static final class Config {
        private final int port;
        private final Path aiRoot;
        private final Path freeRoot;
        private final Path rootsConfigFile;
        private final boolean overrideRoots;

        private Config(int port, Path aiRoot, Path freeRoot, Path rootsConfigFile, boolean overrideRoots) {
            this.port = port;
            this.aiRoot = aiRoot.toAbsolutePath().normalize();
            this.freeRoot = freeRoot.toAbsolutePath().normalize();
            this.rootsConfigFile = rootsConfigFile.toAbsolutePath().normalize();
            this.overrideRoots = overrideRoots;
        }

        private static Config fromArgs(String[] args) {
            int port = DEFAULT_PORT;
            Path home = Paths.get(System.getProperty("user.home", "."));
            Path ai = home.resolve("Videos");
            Path free = home.resolve("Downloads");
            boolean overrideRoots = false;
            for (int i = 0; i < args.length; i++) {
                String arg = args[i];
                if ("--port".equals(arg) && i + 1 < args.length) {
                    port = Integer.parseInt(args[++i]);
                } else if ("--ai".equals(arg) && i + 1 < args.length) {
                    ai = Paths.get(args[++i]);
                    overrideRoots = true;
                } else if ("--free".equals(arg) && i + 1 < args.length) {
                    free = Paths.get(args[++i]);
                    overrideRoots = true;
                } else if ("--help".equals(arg) || "-h".equals(arg)) {
                    System.out.println("用法: gplayer-pc-server [--port 8787] [--ai 目录] [--free 目录]");
                    System.exit(0);
                }
            }
            if (port < 1 || port > 65535) throw new IllegalArgumentException("端口必须在 1-65535 之间");
            return new Config(port, ai, free, defaultRootsConfigFile(), overrideRoots);
        }
    }
}
