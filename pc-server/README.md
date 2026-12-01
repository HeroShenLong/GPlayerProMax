# GPlayer Pro Max 电脑端共享 & 双 GPU AI 实时字幕服务（V7.3.1）

本模块运行在 Windows 电脑上，为同一局域网下的 **GPlayer Pro Max Android 端** 提供：
1. **4K 视频共享与局域网自动发现（Port `8787`）**：HTTP Range 原画播放、UDP 8787 自动发现、缩略图缓存、目录递归搜索、Web 管理页动态增删共享目录。
2. **4K 录屏/老格式实时兼容转码**：
   - `/media-transcoded`：针对 HEVC/WMV/AVI/RMVB 等格式按时间戳重建 FFmpeg 实时流；
   - `/media-audio-compat`：针对 AMD Radeon ReLive 等特殊音轨 4K 视频，保持**视频流无损直通（`-c:v copy`）**，仅将音轨轻转码为标准 48kHz AAC-LC。
3. **零显存常驻 · 双 Vulkan GPU 影院级 AI 实时字幕精校引擎（Port `8788` / `8789` / `8790`）**：
   - 平时处于**零显存休眠态（`0.0 MB` VRAM、`0.000%` CPU）**，玩 4K 游戏零帧率影响；
   - 手机播放视频开启 AI 字幕时，自动无黑框并行拉起 **Whisper Large-v3-Turbo（Vulkan GPU）** + **Qwen2.5-7B-Instruct（Vulkan GPU）**，兼顾超高听写精度、上下文同音错字精校、外语电影级简体中文意译与专业字幕排版；
   - 停止播放闲置满 **3 分钟（`180s`）** 后，自动终止两个 GPU 子进程，将全部显存完整归还显卡。

---

## 一、基础视频共享部署（无需 GPU / Python）

### 1. 环境准备
- 安装 JDK 17+（或使用 Android Studio 自带 JBR）。
- 安装 FFmpeg 并加入系统 `PATH`（推荐 `winget install Gyan.FFmpeg`），或将 `ffmpeg.exe` 放入 `pc-server/tools/ffmpeg.exe`（也可通过环境变量 `FFMPEG_PATH` 指定）。

### 2. 编译与启动
```powershell
# 在项目根目录编译分发包
.\gradlew.bat :pc-server:installDist

# 手动启动服务
pc-server\run-server.bat
```
首次运行后访问本机管理中心 `http://127.0.0.1:8787/`，即可可视化添加、重命名或移除本机要共享的视频目录（配置自动保存到 `%LOCALAPPDATA%\GPlayerProMax\shared-roots.properties`）。

如命令行指定临时目录启动：
```bat
gradlew.bat :pc-server:run --args="--port 8787 --ai D:\Videos --free D:\Movies"
```

### 3. 注册 Windows 登录静默自启（无黑框）
- 双击 `pc-server\install-autostart.bat`：注册 Windows 计划任务 `GPlayer Pro Max PC Video Server`（通过 `wscript.exe //B //Nologo launch-silent.vbs` 静默启动）并在桌面创建管理快捷方式。
- 双击 `pc-server\uninstall-autostart.bat`：一键卸载自启任务与桌面快捷方式。
- 运行日志保存在 `%LOCALAPPDATA%\GPlayerProMax\logs`。

---

## 二、启用双 Vulkan GPU AI 实时字幕精校引擎（支持 AMD / Intel / NVIDIA）

### 1. 创建 Python 独立环境
在 `pc-server/` 目录执行：
```powershell
python -m venv .ai-venv
.\.ai-venv\Scripts\pip install faster-whisper numpy zhconv
```

### 2. 配置 Whisper Vulkan GPU 运行库与模型（推荐，20–40× 提速）
- 从 NuGet `Whisper.net.Runtime.Vulkan`（win-x64）提取以下 5 个 DLL 放入 `pc-server\.ai-vulkan\`：
  - `whisper.dll`、`ggml-whisper.dll`、`ggml-base-whisper.dll`、`ggml-cpu-whisper.dll`、`ggml-vulkan-whisper.dll`
- 下载 `ggml-large-v3-turbo-q5_0.bin`（来自 HuggingFace `ggerganov/whisper.cpp`）放入 `pc-server\.ai-models\`。
- *(注：若未放置 Vulkan 文件，会自动无缝回退到 `faster-whisper` CUDA / CPU 模式。)*

### 3. 配置 Qwen2.5-7B-Instruct Vulkan LLM 精校引擎（上下文同音字纠错 & 电影级意译）
- 从 GitHub `ggml-org/llama.cpp` Releases 下载 `llama-*-bin-win-vulkan-x64.zip`，解压至 `pc-server\.ai-llm\`（确保存在 `llama-server.exe`）。
- 下载 `Qwen2.5-7B-Instruct-Q4_K_M` GGUF（`qwen2.5-7b-instruct-q4_k_m-00001-of-00002.gguf` 与 `00002-of-00002.gguf`，来自 HuggingFace / ModelScope `Qwen/Qwen2.5-7B-Instruct-GGUF`）放入 `pc-server\.ai-models\`。

### 4. 运行状态检查
```powershell
# 查看视频共享服务状态
Invoke-RestMethod http://127.0.0.1:8787/health

# 查看 AI 零显存守护壳状态（sleeping = 0 MB 显存，warm = 正在加速）
Invoke-RestMethod http://127.0.0.1:8788/health

# 手动立即卸载显存（平时闲置 180 秒后也会自动卸载）
Invoke-RestMethod -Method Post http://127.0.0.1:8788/unload
```

---

## 三、主要接口一览

| 接口 | 说明 |
| :--- | :--- |
| `GET /health` | 服务健康状态与版本号 |
| `GET /api/roots` / `/api/list` / `/api/search` | 共享目录列表、目录浏览与递归搜索 |
| `GET /media?path=...` | HTTP Range 原画视频流 |
| `GET /media-audio-compat?path=...&startMs=...` | 视频直通 + 标准 AAC-LC 音频兼容流 |
| `GET /media-transcoded?path=...&startMs=...` | FFmpeg 按时间戳实时转码流 |
| `GET /thumb?path=...` / `/thumb-at?path=...&atMs=...` | 封面与任意时间点预览帧缩略图 |
| `GET /api/ai-subtitles/capabilities` | 探测电脑端 FFmpeg 与 AI 引擎能力 |
| `GET /api/ai-subtitles/audio-chunk` | 极速提取 16kHz 单声道 PCM 切片 |
| `GET /api/ai-subtitles/window` | 电脑视频直接抽取音频并完成双 GPU 精校字幕 |
| `POST /api/ai-subtitles/transcribe-pcm` | 接收手机本机视频 PCM 切片并协同双 GPU 精校 |
