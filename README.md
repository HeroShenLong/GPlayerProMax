# GPlayer Pro Max (V7.3.1)

**120Hz HyperFluid Cinema Video Player for Android + Zero-Idle-VRAM Dual-GPU PC LAN Media & AI Subtitle Server**

一款专为高刷 OLED 旗舰手机与 Windows 局域网影音打造的开源全能播放器与电脑端协同系统：包含 **Android 客户端（Kotlin / Media3 ExoPlayer + LibVLC 双核）** 与 **Windows 电脑端共享 & 双 GPU AI 实时字幕加速服务（Java 17 + Python + Vulkan Whisper Large-v3-Turbo + Vulkan Qwen2.5-7B-Instruct）**。

---

## 核心特性 Highlights

### 1. Android 客户端（`app/`）
- **双核全格式解码**：Media3 ExoPlayer 硬件解码优先 + LibVLC 软硬兜底，支持 4K HEVC/10bit、MKV、AVI、WMV、FLV、RMVB 等全格式；针对 AMD Radeon ReLive 等特殊 4K 录屏音轨自动无损走 `/media-audio-compat`（视频流直通 `-c:v copy` + 洁净 AAC-LC 音频）。
- **120Hz HyperFluid 动效与真实磨砂玻璃 UI**：
  - 实时背景采样磨砂玻璃引擎（`LiveFrostedGlassEngine`），底部悬浮胶囊导航与顶部标题栏呈现真实通透磨砂质感。
  - 相册/文件夹容器无缝展开与收拢动效（`LibraryNavigationMotion`）、竖屏转横屏丝滑过渡、统一 Bento 液态玻璃二级菜单（`PlaybackToolHost` / `SettingsScreen`）。
  - 精致紧凑固定尺寸长按倍速微胶囊（`2.5× 倍速`）、单手手势精调（亮度/音量/200% 音量增强/双击连击/垂直精调进度条/居中下拉关闭）、全片 12 帧场景预览墙、右侧滑出选集抽屉、画中画（PiP）、6 套 GPU 硬件色彩矩阵滤镜与流光溢彩背景。
- **离线 + 混合 AI 实时双语字幕**：
  - 支持手机端纯离线识别与中/英/日互译（Sherpa-ONNX `SenseVoice-Small INT8` + `Silero VAD` + `OPUS-MT` / `FuguMT` INT8 ONNX），内置 5,071 词条离线繁简转换词典（`zh_t2s.tsv`），默认任何语种均输出纯简体中文。
  - 零锯齿多通道矢量光晕渲染（`OpticalSubtitleTextView`）、8 套现代流媒体与影院预设（Apple TV+、Netflix 4K、Infuse Pro、IMAX Laser Gold、Criterion Serif、Disney+ 等）、对称两行影院断行排版（`CinemaSubtitleFormatter`）以及首次识别 2.8 秒自动隐藏的语种纠偏胶囊。
  - 局域网连接电脑时，自动无缝协同电脑端双 GPU 旗舰引擎（含本机视频离线转算力 offload），逐句流式优先上屏。

### 2. Windows 电脑端服务（`pc-server/`）
- **局域网 4K 视频共享与自动发现（Port `8787`）**：
  - 纯 Java 17 轻量服务，支持 UDP 8787 局域网自动发现、HTTP Range 4K 原画直出、FFmpeg 按时间戳转码（`/media-transcoded`）、无损视频直通音频兼容流（`/media-audio-compat`）、持久化缩略图缓存与 Web 管理中心（动态增删改共享目录）。
- **零显存常驻 · 双 Vulkan GPU 影院级 AI 字幕精校引擎（Port `8788` / `8789` / `8790`）**：
  - **支持 AMD Radeon（RX 7000 等）/ Intel / NVIDIA 显卡 Vulkan 加速**：
    - 听写模型：`whisper.cpp` Vulkan 原生加速 **`OpenAI Whisper Large-v3-Turbo`（Q5_0）**，25 秒音频仅 ~`0.6 秒`（比 CPU 快 20–40 倍）。
    - 上下文精校与意译：`llama.cpp` Vulkan 原生加速 **`Qwen2.5-7B-Instruct`（Q4_K_M）**，结合前后句与跨窗滚动语境自动纠正同音错别字/成语/游戏术语，并将日语/英语等外语直出为自然流畅的电影字幕组级简体中文。
    - 自动影院字幕结构重构（`subtitle_refiner.py`）：合并短促闪烁碎片、按标点比例拆长句、去除句末多余句号逗号。
  - **零游戏性能损耗（On-Demand Auto-Wake & Auto-Sleep）**：
    - `8788` 为纯 Python 轻量守护壳（空闲时实测 **`0.000%` CPU、`~2–3 MB` 物理内存、`0.0 MB` 显存**），不占用游戏显存；
    - 手机打开视频请求字幕时自动无黑框并行唤醒双 GPU 引擎（冷唤醒约 `~5 秒`，热态每窗 `~1.0–1.4 秒`）；
    - 停播闲置满 **3 分钟（180s）** 后自动销毁双 GPU 子进程，**100% 完整归还显卡显存**。
  - 支持 Windows 登录静默自启动（`wscript.exe //B //Nologo launch-silent.vbs`，全程无黑框）。

---

## 工程结构 Project Structure

```text
GPlayerProMax/
├── app/                                # Android 客户端 (Kotlin, MinSDK 26, TargetSDK 36)
│   ├── libs/                           # Sherpa-ONNX 静态链接 AAR
│   └── src/main/
│       ├── assets/ai_models/           # zh_t2s.tsv 繁简词典与离线模型配置 (大体积 .onnx 需按下方说明下载)
│       ├── java/com/gaorfan/gplayerpromax/
│       │   ├── MainActivity.kt         # 主片库、相册/本地/电脑视图与实时磨砂玻璃 UI
│       │   ├── PlayerActivity.kt       # 双核影院播放页、手势、字幕与音画控制
│       │   ├── AiSubtitleController.kt # 超前缓冲、双端协同与逐句流式调度器
│       │   ├── AiSubtitleOverlayView.kt# 多通道矢量光晕字幕渲染器
│       │   ├── CinemaSubtitleFormatter.kt # 对称两行影院排版与标点净化
│       │   ├── OnDeviceAsrEngine.kt    # SenseVoice + Silero VAD 离线识别
│       │   ├── OfflineNmtTranslator.kt # MarianMT / FuguMT 离线三语翻译
│       │   ├── ZhSimplifiedConverter.kt# 5,071 词条离线最长匹配繁转简引擎
│       │   └── ...
│       └── res/                        # 布局、图标与视觉 Token
├── pc-server/                          # Windows 电脑端局域网服务与双 GPU AI 字幕引擎
│   ├── src/main/java/.../GPlayerPcServer.java # Java 17 局域网媒体/转码/缩略图/AI 代理服务
│   ├── ai_subtitle_worker.py           # 零显存按需唤醒守护壳 & Vulkan Whisper 调度器
│   ├── whisper_vulkan.py               # whisper.cpp Vulkan DLL (ctypes) 绑定层
│   ├── subtitle_refiner.py             # Qwen2.5-7B 上下文同音字精校、电影意译与结构重构
│   ├── launch-server.ps1               # 静默健康检查、热升级与服务拉起脚本
│   ├── launch-silent.vbs               # 无黑框静默启动入口
│   ├── install-autostart.bat           # 一键注册 Windows 开机静默自启 + 桌面快捷方式
│   └── README.md                       # 电脑端详细部署与 GPU 模型配置说明
├── build.gradle.kts
├── settings.gradle.kts
└── LICENSE                             # MIT License
```

---

## 快速构建 Quick Start

### 环境要求
- **Android 端**：JDK 17（或 Android Studio JBR）、Android SDK 36
- **电脑端**：JDK 17、FFmpeg（推荐 `winget install Gyan.FFmpeg` 或放入 `pc-server/tools/ffmpeg.exe`）、Python 3.10+（如需 AI 字幕加速）

### 1. 编译 Android APK & 运行单元测试

```powershell
# 运行全部单元测试与 Lint 校验
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug

# 编译 Debug / Release APK
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:assembleRelease
```

### 2. 启动 Windows 电脑端共享服务

```powershell
# 编译电脑端分发包
.\gradlew.bat :pc-server:installDist

# 手动启动服务（管理页默认 http://127.0.0.1:8787/）
pc-server\run-server.bat

# 或注册 Windows 开机静默自启动（无黑框）
pc-server\install-autostart.bat
```

### 3. 可选：下载离线 AI 模型权重（因单文件超 GitHub 100 MB 限制，仓库不含权重二进制）

- **手机端纯离线 AI 模型**（放入 `app/src/main/assets/ai_models/` 后重新编译 APK 即可全离线运行）：
  - ASR：`asr/sensevoice/model.int8.onnx`（`Sherpa-ONNX SenseVoice-Small INT8`）
  - VAD：`vad/silero_vad.onnx`（`Silero VAD v5`）
  - NMT：`nmt/{en-zh,zh-en,ja-en,en-ja}/{encoder.onnx,decoder.onnx,tokenizer.json}`（`Helsinki-NLP OPUS-MT` & `staka/fugumt` ONNX 导出）
- **电脑端双 Vulkan GPU 精校模型**（详细步骤见 [pc-server/README.md](pc-server/README.md)）：
  - Whisper GPU 运行库：`Whisper.net.Runtime.Vulkan` win-x64 DLLs → `pc-server/.ai-vulkan/`
  - Whisper 权重：`ggml-large-v3-turbo-q5_0.bin`（`ggerganov/whisper.cpp`）→ `pc-server/.ai-models/`
  - LLM GPU 运行库：`ggml-org/llama.cpp` `llama-*-bin-win-vulkan-x64.zip` → `pc-server/.ai-llm/`
  - LLM 权重：`Qwen2.5-7B-Instruct-Q4_K_M` GGUF → `pc-server/.ai-models/`

---

## 开源协议 License

本项目基于 [MIT License](LICENSE) 开源。
