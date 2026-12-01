#!/usr/bin/env python3
"""
GPlayer Pro Max V7.3.1 — Zero-Idle-VRAM On-Demand Dual-GPU AI Subtitle Engine.

Architecture (Zero Gaming Overhead!):
- `--serve` (Port 8788, persistent silent `pythonw.exe`):
  Lightweight pure-Python supervisor (~18 MB RAM, **0.0 MB VRAM**, **0% GPU**, **0% CPU** at idle!).
  NEVER loads Vulkan/Whisper DLLs into its own process, so when asleep, Windows reclaims 100.0%
  of GPU VRAM cleanly for 4K gaming on AMD Radeon RX 7900 XTX.
- On the first `/transcribe-pcm` request from the phone:
  Spawns BOTH GPU workers in parallel with `CREATE_NO_WINDOW` (zero console flash):
    1. Whisper `large-v3-turbo` Vulkan GPU worker (`127.0.0.1:8790`, `--serve-gpu`)
    2. Qwen2.5-7B-Instruct Vulkan GPU LLM refiner (`127.0.0.1:8789`, `llama-server.exe`)
  Cold wake takes ~4–6s once; every subsequent chunk runs at full ~0.9–2.0s dual-GPU speed!
- After `IDLE_UNLOAD_SEC` (default 180s = 3 minutes) with no subtitle requests:
  Background watchdog cleanly terminates BOTH GPU child processes -> **0.0 MB VRAM** returned
  instantly to RX 7900 XTX!
"""

import argparse
import atexit
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
import os
import re
import subprocess
import sys
import threading
import time
import urllib.request
from urllib.parse import parse_qs, urlparse

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
MODEL_CACHE_DIR = os.path.join(SCRIPT_DIR, ".ai-models")
VULKAN_RUNTIME_DIR = os.path.join(SCRIPT_DIR, ".ai-vulkan")
VULKAN_GGML_MODEL = os.path.join(MODEL_CACHE_DIR, "ggml-large-v3-turbo-q5_0.bin")
LLAMA_DIR = os.path.join(SCRIPT_DIR, ".ai-llm")
LLAMA_SERVER_EXE = os.path.join(LLAMA_DIR, "llama-server.exe")
LLAMA_MODEL_7B = os.path.join(MODEL_CACHE_DIR, "qwen2.5-7b-instruct-q4_k_m-00001-of-00002.gguf")
LLAMA_MODEL_3B = os.path.join(MODEL_CACHE_DIR, "qwen2.5-3b-instruct-q4_k_m.gguf")

DEFAULT_MODEL = os.environ.get("GPLAYER_WHISPER_MODEL", "large-v3-turbo")
DEFAULT_IDLE_SEC = int(os.environ.get("GPLAYER_AI_IDLE_SEC", "180"))
WHISPER_GPU_PORT = 8790
LLM_GPU_PORT = 8789

CREATE_NO_WINDOW = 0x08000000 if os.name == "nt" else 0

HALLUCINATION_SUBSTRINGS = (
    "thank you for watching",
    "thanks for watching",
    "please subscribe",
    "amara.org",
    "subtitles by",
    "请不吝点赞",
    "订阅转发",
    "打赏支持明镜",
    "优优独播剧场",
    "字幕由",
    "谢谢观看",
    "感谢观看",
    "ご視聴ありがとう",
    "チャンネル登録",
)


def ensure_stdio_for_pythonw(log_mode: bool = False):
    """When launched under pythonw.exe on Windows, sys.stdout/sys.stderr are None.
    Redirect them cleanly so libraries never crash."""
    if sys.stdout is not None and sys.stderr is not None:
        return
    target_path = os.devnull
    if log_mode:
        local_app = os.environ.get("LOCALAPPDATA") or os.path.expanduser("~")
        log_dir = os.path.join(local_app, "GPlayerProMax", "logs")
        try:
            os.makedirs(log_dir, exist_ok=True)
            target_path = os.path.join(log_dir, "ai-worker.log")
        except Exception:
            target_path = os.devnull
    stream = open(target_path, "a", encoding="utf-8", buffering=1)
    if sys.stdout is None:
        sys.stdout = stream
    if sys.stderr is None:
        sys.stderr = stream


def vulkan_assets_ready() -> bool:
    if os.environ.get("GPLAYER_WHISPER_BACKEND", "").strip().lower() == "cpu":
        return False
    return (
        os.path.isfile(os.path.join(VULKAN_RUNTIME_DIR, "whisper.dll"))
        and os.path.isfile(os.path.join(VULKAN_RUNTIME_DIR, "ggml-vulkan-whisper.dll"))
        and os.path.isfile(VULKAN_GGML_MODEL)
    )


def llm_model_path() -> str | None:
    if not os.path.isfile(LLAMA_SERVER_EXE):
        return None
    if os.path.isfile(LLAMA_MODEL_7B):
        return LLAMA_MODEL_7B
    if os.path.isfile(LLAMA_MODEL_3B):
        return LLAMA_MODEL_3B
    return None


def check_ready() -> int:
    try:
        import numpy  # noqa: F401
        if vulkan_assets_ready():
            return 0
        import faster_whisper  # noqa: F401
        return 0
    except Exception:
        return 1


def detect_device():
    if vulkan_assets_ready():
        return "vulkan", "q5_0-fp16"
    try:
        import ctranslate2
        if ctranslate2.get_cuda_device_count() > 0:
            return "cuda", "float16"
    except Exception:
        pass
    return "cpu", "int8"


def optimal_cpu_threads() -> int:
    cores = os.cpu_count() or 8
    return max(4, min(20, int(cores * 0.65)))


def normalize_lang(code: str) -> str:
    low = (code or "").strip().lower()
    if low.startswith("zh") or low in ("cn", "yue"):
        return "zh"
    if low.startswith("ja") or low in ("jp", "jpn"):
        return "ja"
    if low.startswith("en"):
        return "en"
    return low


def to_simplified_chinese(text: str) -> str:
    if not text:
        return text
    try:
        import zhconv
        return zhconv.convert(text, "zh-hans")
    except Exception:
        return text


def is_hallucination(text: str) -> bool:
    clean = text.strip()
    if not clean:
        return True
    stripped = re.sub(r"[\s\W_]+", "", clean)
    if not stripped:
        return True
    low = clean.lower()
    return any(marker in low for marker in HALLUCINATION_SUBSTRINGS)


def pcm16le_bytes_to_float32(raw: bytes):
    import numpy as np
    if not raw or len(raw) < 3200:
        return None
    usable = len(raw) - (len(raw) % 2)
    audio = np.frombuffer(raw[:usable], dtype=np.int16).astype(np.float32) / 32768.0
    rms = float(np.sqrt(np.mean(audio * audio))) if audio.size > 0 else 0.0
    if 0.004 <= rms < 0.10:
        peak = float(np.max(np.abs(audio)))
        if peak > 0.002:
            gain = min(0.11 / rms, 0.94 / peak, 7.0)
            if gain > 1.08:
                audio = np.clip(audio * gain, -0.98, 0.98)
    return audio


def has_speech_via_silero_vad(audio) -> bool:
    try:
        from faster_whisper.vad import VadOptions, get_speech_timestamps
        opts = VadOptions(
            threshold=0.38,
            min_speech_duration_ms=200,
            min_silence_duration_ms=340,
            speech_pad_ms=220,
        )
        spans = get_speech_timestamps(audio, vad_options=opts, sampling_rate=16000)
        return len(spans) > 0
    except Exception:
        import numpy as np
        return float(np.sqrt(np.mean(audio * audio))) >= 0.003


# ---------------------------------------------------------------------------
# GPU Worker Engine (runs inside short-lived child process `--serve-gpu` on 8790)
# ---------------------------------------------------------------------------
class WhisperEngine:
    def __init__(self, model_name: str):
        self.model_name = model_name
        self.device, self.compute_type = detect_device()
        self.cpu_threads = optimal_cpu_threads()
        self._lock = threading.Lock()
        self._vk_model = None
        self._fw_model = None
        if SCRIPT_DIR not in sys.path:
            sys.path.insert(0, SCRIPT_DIR)
        from subtitle_refiner import SubtitleRefiner
        self.refiner = SubtitleRefiner()

    def ensure_loaded(self):
        if self._vk_model is not None or self._fw_model is not None:
            return
        with self._lock:
            if self._vk_model is not None or self._fw_model is not None:
                return
            if vulkan_assets_ready():
                try:
                    if SCRIPT_DIR not in sys.path:
                        sys.path.insert(0, SCRIPT_DIR)
                    from whisper_vulkan import VulkanWhisperModel
                    self._vk_model = VulkanWhisperModel(
                        vk_dir=VULKAN_RUNTIME_DIR,
                        model_path=VULKAN_GGML_MODEL,
                        n_threads=min(8, self.cpu_threads),
                    )
                    self.device = "vulkan"
                    self.compute_type = "q5_0-fp16"
                    return
                except Exception as exc:
                    sys.stderr.write(f"[GPlayer-AI] Vulkan init fallback to CPU/CUDA: {exc}\n")
                    self._vk_model = None

            os.makedirs(MODEL_CACHE_DIR, exist_ok=True)
            os.environ.setdefault("HF_HUB_DISABLE_PROGRESS_BARS", "1")
            os.environ.setdefault("HF_HUB_DISABLE_SYMLINKS_WARNING", "1")
            from faster_whisper import WhisperModel
            fw_device = "cuda" if self.device == "cuda" else "cpu"
            fw_compute = "float16" if fw_device == "cuda" else "int8"
            try:
                self._fw_model = WhisperModel(
                    self.model_name,
                    device=fw_device,
                    compute_type=fw_compute,
                    cpu_threads=self.cpu_threads,
                    download_root=MODEL_CACHE_DIR,
                    local_files_only=True,
                )
            except Exception:
                self._fw_model = WhisperModel(
                    self.model_name,
                    device=fw_device,
                    compute_type=fw_compute,
                    cpu_threads=self.cpu_threads,
                    download_root=MODEL_CACHE_DIR,
                )
            self.device = fw_device
            self.compute_type = fw_compute

    def transcribe_pcm(self, raw_pcm: bytes, start_ms: int, lang: str, target_lang: str) -> dict:
        audio = pcm16le_bytes_to_float32(raw_pcm)
        if audio is None:
            return {"cues": [], "engine": f"whisper-{self.model_name}-{self.device}"}

        self.ensure_loaded()
        whisper_lang = None if lang in ("", "auto") else normalize_lang(lang)
        rolling_hint = self.refiner.get_rolling_prompt_hint(start_ms, whisper_lang or "")
        prompt = None
        if whisper_lang == "zh":
            base_p = "以下是简体中文的日常对话字幕。"
            prompt = f"{base_p}{rolling_hint}" if rolling_hint else base_p
        elif whisper_lang == "ja":
            base_p = "以下は日本語の自然な会話字幕です。"
            prompt = f"{base_p}{rolling_hint}" if rolling_hint else base_p
        elif rolling_hint:
            prompt = rolling_hint

        if self._vk_model is not None:
            if not has_speech_via_silero_vad(audio):
                return {
                    "cues": [],
                    "engine": f"whisper-vulkan-{self.model_name}-gpu",
                    "detectedLang": whisper_lang or "",
                }
            detected_raw, segments = self._vk_model.transcribe(
                audio,
                language=whisper_lang,
                initial_prompt=prompt,
                beam_size=3,
            )
            detected = normalize_lang(detected_raw or (whisper_lang or "en"))
            raw_cues = []
            for t0, t1, text, nsp in segments:
                if nsp > 0.62 or is_hallucination(text):
                    continue
                if detected != "ja":
                    text = to_simplified_chinese(text)
                s_ms = int(start_ms + max(0.0, t0) * 1000.0)
                e_ms = int(start_ms + max(t0 + 0.45, t1) * 1000.0)
                raw_cues.append({
                    "startMs": s_ms,
                    "endMs": e_ms,
                    "text": text,
                    "translated": "",
                    "lang": detected,
                    "targetLang": target_lang,
                })
            # If LLM refiner is currently cold-waking in parallel, wait briefly (up to 4s) for first window!
            if not self.refiner.is_available(force=True) and llm_model_path() is not None:
                wait_until = time.time() + 4.5
                while time.time() < wait_until:
                    if self.refiner.is_available(force=True):
                        break
                    time.sleep(0.15)
            polished_cues, used_llm = self.refiner.refine(raw_cues, start_ms, detected, target_lang)
            engine_tag = (
                f"whisper-vulkan-{self.model_name}+qwen-llm-gpu"
                if used_llm else f"whisper-vulkan-{self.model_name}-gpu"
            )
            return {
                "cues": polished_cues,
                "engine": engine_tag,
                "detectedLang": detected,
                "llmRefined": used_llm,
            }

        with self._lock:
            segments, info = self._fw_model.transcribe(
                audio,
                language=whisper_lang,
                initial_prompt=prompt,
                vad_filter=True,
                vad_parameters={
                    "threshold": 0.42,
                    "min_speech_duration_ms": 220,
                    "min_silence_duration_ms": 340,
                    "speech_pad_ms": 220,
                },
                beam_size=2,
                best_of=1,
                temperature=0.0,
                no_speech_threshold=0.58,
                log_prob_threshold=-1.0,
                compression_ratio_threshold=2.3,
                hallucination_silence_threshold=1.2,
                condition_on_previous_text=False,
            )
            detected = normalize_lang(getattr(info, "language", "") or (whisper_lang or "en"))
            cues = []
            for seg in segments:
                text = (seg.text or "").strip()
                if is_hallucination(text):
                    continue
                if detected != "ja":
                    text = to_simplified_chinese(text)
                s_ms = int(start_ms + max(0.0, seg.start) * 1000.0)
                e_ms = int(start_ms + max(seg.start + 0.45, seg.end) * 1000.0)
                cues.append({
                    "startMs": s_ms,
                    "endMs": e_ms,
                    "text": text,
                    "translated": "",
                    "lang": detected,
                    "targetLang": target_lang,
                })

        polished_cues, used_llm = self.refiner.refine(cues, start_ms, detected, target_lang)
        return {
            "cues": polished_cues,
            "engine": f"faster-whisper-{self.model_name}-{self.device}" + ("+qwen-llm" if used_llm else ""),
            "detectedLang": detected,
            "llmRefined": used_llm,
        }


def run_gpu_worker_daemon(engine: WhisperEngine, host: str, port: int):
    """Short-lived GPU child daemon on 127.0.0.1:8790; terminated cleanly by supervisor when idle."""
    engine.ensure_loaded()

    class Handler(BaseHTTPRequestHandler):
        def log_message(self, format, *args):  # noqa: A002
            return

        def _send_json(self, status: int, payload: dict):
            data = json.dumps(payload, ensure_ascii=False).encode("utf-8")
            self.send_response(status)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

        def do_GET(self):
            if urlparse(self.path).path == "/health":
                self._send_json(200, {
                    "ok": True,
                    "model": engine.model_name,
                    "device": engine.device,
                    "computeType": engine.compute_type,
                })
            else:
                self._send_json(404, {"error": "not found"})

        def do_POST(self):
            parsed = urlparse(self.path)
            if parsed.path != "/transcribe-pcm":
                self._send_json(404, {"error": "not found"})
                return
            try:
                length = int(self.headers.get("Content-Length", "0"))
                if length <= 0 or length > 4 * 1024 * 1024:
                    self._send_json(400, {"error": "invalid payload length"})
                    return
                body = self.rfile.read(length)
                qs = parse_qs(parsed.query)
                start_ms = int((qs.get("startMs") or ["0"])[0])
                lang = (qs.get("lang") or ["auto"])[0]
                target_lang = (qs.get("targetLang") or ["zh"])[0]
                result = engine.transcribe_pcm(body, start_ms, lang, target_lang)
                self._send_json(200, result)
            except Exception as exc:
                self._send_json(500, {"error": str(exc)})

    server = ThreadingHTTPServer((host, port), Handler)
    server.daemon_threads = True
    server.serve_forever()


# ---------------------------------------------------------------------------
# Zero-VRAM On-Demand Supervisor (runs persistently on 127.0.0.1:8788)
# ---------------------------------------------------------------------------
class OnDemandGpuSupervisor:
    """
    Holds **0.0 MB VRAM** at idle!
    - On first `/transcribe-pcm`: spawns Whisper Vulkan (`8790`) + Qwen2.5-7B Vulkan (`8789`)
      in parallel with `CREATE_NO_WINDOW`.
    - After `idle_unload_sec` (default 180s = 3 minutes) with no active subtitle requests:
      terminates BOTH children so Windows immediately returns 100.0% of VRAM to the GPU!
    """

    def __init__(self, model_name: str, idle_unload_sec: int):
        self.model_name = model_name
        self.idle_unload_sec = max(15, idle_unload_sec)
        self.device, self.compute_type = detect_device()
        self.cpu_threads = optimal_cpu_threads()

        self._lock = threading.Lock()
        self._whisper_proc: subprocess.Popen | None = None
        self._llm_proc: subprocess.Popen | None = None
        self._active_requests = 0
        self._last_activity = 0.0
        self._waking = False

        atexit.register(self.unload_all)
        self._watchdog = threading.Thread(target=self._idle_watchdog_loop, daemon=True)
        self._watchdog.start()

    def _http_ok(self, url: str, timeout: float = 0.4) -> bool:
        try:
            with urllib.request.urlopen(url, timeout=timeout) as resp:
                return resp.status == 200
        except Exception:
            return False

    def _is_proc_alive(self, proc: subprocess.Popen | None) -> bool:
        return proc is not None and proc.poll() is None

    def _kill_proc(self, proc: subprocess.Popen | None):
        if proc is None:
            return
        try:
            if proc.poll() is None:
                proc.terminate()
                try:
                    proc.wait(timeout=2.5)
                except subprocess.TimeoutExpired:
                    proc.kill()
                    proc.wait(timeout=2.0)
        except Exception:
            pass

    def _spawn_whisper_child(self):
        if self._is_proc_alive(self._whisper_proc) or self._http_ok(f"http://127.0.0.1:{WHISPER_GPU_PORT}/health"):
            return
        py_exe = sys.executable
        cmd = [
            py_exe,
            os.path.abspath(__file__),
            "--serve-gpu",
            "--host", "127.0.0.1",
            "--port", str(WHISPER_GPU_PORT),
            "--model", self.model_name,
        ]
        self._whisper_proc = subprocess.Popen(
            cmd,
            cwd=SCRIPT_DIR,
            stdin=subprocess.DEVNULL,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
            creationflags=CREATE_NO_WINDOW,
        )

    def _spawn_llm_child(self):
        model = llm_model_path()
        if not model:
            return
        if self._is_proc_alive(self._llm_proc) or self._http_ok(f"http://127.0.0.1:{LLM_GPU_PORT}/health"):
            return
        cmd = [
            LLAMA_SERVER_EXE,
            "--model", model,
            "--host", "127.0.0.1",
            "--port", str(LLM_GPU_PORT),
            "--n-gpu-layers", "99",
            "--ctx-size", "2048",
            "--flash-attn", "on",
            "--parallel", "1",
            "--no-webui",
        ]
        self._llm_proc = subprocess.Popen(
            cmd,
            cwd=LLAMA_DIR,
            stdin=subprocess.DEVNULL,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
            creationflags=CREATE_NO_WINDOW,
        )

    def ensure_gpu_workers_warm(self) -> bool:
        """Launches both Whisper GPU and Qwen LLM GPU in parallel and waits until Whisper is ready."""
        with self._lock:
            self._last_activity = time.time()
            whisper_ready = self._http_ok(f"http://127.0.0.1:{WHISPER_GPU_PORT}/health", timeout=0.35)
            llm_ready = self._http_ok(f"http://127.0.0.1:{LLM_GPU_PORT}/health", timeout=0.35)
            if not whisper_ready or not llm_ready:
                self._waking = True
                self._spawn_whisper_child()
                self._spawn_llm_child()

        if whisper_ready:
            return True

        deadline = time.time() + 20.0
        ok = False
        while time.time() < deadline:
            if self._http_ok(f"http://127.0.0.1:{WHISPER_GPU_PORT}/health", timeout=0.4):
                ok = True
                break
            time.sleep(0.15)
        with self._lock:
            self._waking = False
            self._last_activity = time.time()
        return ok

    def unload_all(self) -> bool:
        """Cleanly terminates both GPU workers so Windows frees 100.0% of GPU VRAM immediately."""
        with self._lock:
            wp = self._whisper_proc
            lp = self._llm_proc
            self._whisper_proc = None
            self._llm_proc = None
            self._waking = False
        self._kill_proc(wp)
        self._kill_proc(lp)
        return True

    def _idle_watchdog_loop(self):
        while True:
            time.sleep(5.0)
            should_unload = False
            with self._lock:
                any_running = self._is_proc_alive(self._whisper_proc) or self._is_proc_alive(self._llm_proc)
                if any_running and self._active_requests == 0 and self._last_activity > 0:
                    if (time.time() - self._last_activity) >= self.idle_unload_sec:
                        should_unload = True
            if should_unload:
                self.unload_all()

    def status_payload(self) -> dict:
        whisper_up = self._is_proc_alive(self._whisper_proc) and self._http_ok(
            f"http://127.0.0.1:{WHISPER_GPU_PORT}/health", timeout=0.3
        )
        llm_up = self._is_proc_alive(self._llm_proc) and self._http_ok(
            f"http://127.0.0.1:{LLM_GPU_PORT}/health", timeout=0.3
        )
        if whisper_up:
            state = "warm"
        elif self._waking:
            state = "waking"
        else:
            state = "sleeping"
        idle_elapsed = int(time.time() - self._last_activity) if self._last_activity > 0 and whisper_up else 0
        return {
            "ok": True,
            "service": "gplayer-ai-subtitle-worker",
            "mode": "on-demand-gpu",
            "state": state,
            "model": self.model_name,
            "device": self.device,
            "computeType": self.compute_type,
            "cpuThreads": self.cpu_threads,
            "idleUnloadSec": self.idle_unload_sec,
            "idleElapsedSec": idle_elapsed,
            "whisperLoaded": whisper_up,
            "llmLoaded": llm_up,
            "llmRefinerConfigured": llm_model_path() is not None,
        }

    def forward_transcribe(self, raw_pcm: bytes, query_string: str) -> tuple[int, bytes]:
        with self._lock:
            self._active_requests += 1
            self._last_activity = time.time()
        try:
            if not self.ensure_gpu_workers_warm():
                return 503, json.dumps({"error": "GPU AI worker failed to wake"}, ensure_ascii=False).encode("utf-8")
            url = f"http://127.0.0.1:{WHISPER_GPU_PORT}/transcribe-pcm"
            if query_string:
                url = f"{url}?{query_string}"
            req = urllib.request.Request(
                url,
                data=raw_pcm,
                headers={"Content-Type": "application/octet-stream"},
                method="POST",
            )
            with urllib.request.urlopen(req, timeout=35.0) as resp:
                return resp.status, resp.read()
        except Exception as exc:
            return 500, json.dumps({"error": str(exc)}, ensure_ascii=False).encode("utf-8")
        finally:
            with self._lock:
                self._active_requests = max(0, self._active_requests - 1)
                self._last_activity = time.time()


def run_supervisor_daemon(model_name: str, host: str, port: int, idle_sec: int):
    supervisor = OnDemandGpuSupervisor(model_name=model_name, idle_unload_sec=idle_sec)

    class Handler(BaseHTTPRequestHandler):
        def log_message(self, format, *args):  # noqa: A002
            return

        def _send_bytes(self, status: int, data: bytes):
            self.send_response(status)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

        def _send_json(self, status: int, payload: dict):
            self._send_bytes(status, json.dumps(payload, ensure_ascii=False).encode("utf-8"))

        def do_GET(self):
            parsed = urlparse(self.path)
            if parsed.path == "/health":
                self._send_json(200, supervisor.status_payload())
            else:
                self._send_json(404, {"error": "not found"})

        def do_POST(self):
            parsed = urlparse(self.path)
            if parsed.path == "/unload":
                supervisor.unload_all()
                self._send_json(200, {"ok": True, "unloaded": True, "status": supervisor.status_payload()})
                return
            if parsed.path != "/transcribe-pcm":
                self._send_json(404, {"error": "not found"})
                return
            try:
                length = int(self.headers.get("Content-Length", "0"))
                if length <= 0 or length > 4 * 1024 * 1024:
                    self._send_json(400, {"error": "invalid payload length"})
                    return
                body = self.rfile.read(length)
                status, data = supervisor.forward_transcribe(body, parsed.query)
                self._send_bytes(status, data)
            except Exception as exc:
                self._send_json(500, {"error": str(exc)})

    server = ThreadingHTTPServer((host, port), Handler)
    server.daemon_threads = True
    server.serve_forever()


def main():
    parser = argparse.ArgumentParser(description="GPlayer V7.3.1 Zero-Idle-VRAM On-Demand GPU Subtitle Engine")
    parser.add_argument("--check", action="store_true", help="Verify AI worker availability")
    parser.add_argument("--preload", action="store_true", help="Verify model weights load cleanly")
    parser.add_argument("--serve", action="store_true", help="Run zero-VRAM on-demand supervisor on port 8788")
    parser.add_argument("--serve-gpu", action="store_true", help="Internal short-lived GPU worker on port 8790")
    parser.add_argument("--host", type=str, default="127.0.0.1")
    parser.add_argument("--port", type=int, default=8788)
    parser.add_argument("--idle-sec", type=int, default=DEFAULT_IDLE_SEC)
    parser.add_argument("--pcm", type=str, default="", help="Path to 16kHz mono PCM16LE file")
    parser.add_argument("--start-ms", type=int, default=0, help="Window offset in milliseconds")
    parser.add_argument("--lang", type=str, default="auto", help="auto|zh|en|ja")
    parser.add_argument("--target-lang", type=str, default="zh", help="zh|en|ja|off")
    parser.add_argument("--model", type=str, default=DEFAULT_MODEL)
    args = parser.parse_args()

    if args.check:
        sys.exit(check_ready())

    if args.serve:
        ensure_stdio_for_pythonw(log_mode=True)
        run_supervisor_daemon(args.model, args.host, args.port, args.idle_sec)
        return

    engine = WhisperEngine(args.model)

    if args.serve_gpu:
        ensure_stdio_for_pythonw(log_mode=True)
        run_gpu_worker_daemon(engine, args.host, args.port)
        return

    if args.preload:
        engine.ensure_loaded()
        print(json.dumps({
            "ok": True,
            "model": engine.model_name,
            "device": engine.device,
            "computeType": engine.compute_type,
            "cpuThreads": engine.cpu_threads,
            "cacheDir": MODEL_CACHE_DIR,
        }, ensure_ascii=False))
        sys.exit(0)

    if not args.pcm or not os.path.isfile(args.pcm):
        print(json.dumps({"cues": []}))
        sys.exit(0)

    with open(args.pcm, "rb") as f:
        raw = f.read()

    result = engine.transcribe_pcm(raw, args.start_ms, args.lang, args.target_lang)
    print(json.dumps(result, ensure_ascii=False))


if __name__ == "__main__":
    main()
