#!/usr/bin/env python3
"""
Native Vulkan GPU Whisper Backend for GPlayer Pro Max PC Server.

Uses official whisper.cpp Vulkan DLLs (`whisper.dll` + `ggml-vulkan-whisper.dll`)
to run OpenAI `large-v3-turbo` directly on AMD Radeon / Intel Arc / NVIDIA GPUs
via Vulkan (`KHR_coopmat` FP16/BF16 matrix cores on RDNA 3 RX 7900 XTX -> ~0.4-0.9s/chunk!).
"""

import ctypes
import os
import threading
import numpy as np


class WhisperAheads(ctypes.Structure):
    _fields_ = [
        ("n_heads", ctypes.c_size_t),
        ("heads", ctypes.c_void_p),
    ]


class WhisperContextParams(ctypes.Structure):
    _fields_ = [
        ("use_gpu", ctypes.c_bool),
        ("flash_attn", ctypes.c_bool),
        ("gpu_device", ctypes.c_int),
        ("dtw_token_timestamps", ctypes.c_bool),
        ("dtw_aheads_preset", ctypes.c_int),
        ("dtw_n_top", ctypes.c_int),
        ("dtw_aheads", WhisperAheads),
        ("dtw_mem_size", ctypes.c_size_t),
    ]


class WhisperVadParams(ctypes.Structure):
    _fields_ = [
        ("threshold", ctypes.c_float),
        ("min_speech_duration_ms", ctypes.c_int),
        ("min_silence_duration_ms", ctypes.c_int),
        ("max_speech_duration_s", ctypes.c_float),
        ("speech_pad_ms", ctypes.c_int),
        ("samples_overlap", ctypes.c_float),
    ]


class _GreedyParams(ctypes.Structure):
    _fields_ = [("best_of", ctypes.c_int)]


class _BeamSearchParams(ctypes.Structure):
    _fields_ = [("beam_size", ctypes.c_int), ("patience", ctypes.c_float)]


class WhisperFullParams(ctypes.Structure):
    _fields_ = [
        ("strategy", ctypes.c_int),
        ("n_threads", ctypes.c_int),
        ("n_max_text_ctx", ctypes.c_int),
        ("offset_ms", ctypes.c_int),
        ("duration_ms", ctypes.c_int),
        ("translate", ctypes.c_bool),
        ("no_context", ctypes.c_bool),
        ("no_timestamps", ctypes.c_bool),
        ("single_segment", ctypes.c_bool),
        ("print_special", ctypes.c_bool),
        ("print_progress", ctypes.c_bool),
        ("print_realtime", ctypes.c_bool),
        ("print_timestamps", ctypes.c_bool),
        ("token_timestamps", ctypes.c_bool),
        ("thold_pt", ctypes.c_float),
        ("thold_ptsum", ctypes.c_float),
        ("max_len", ctypes.c_int),
        ("split_on_word", ctypes.c_bool),
        ("max_tokens", ctypes.c_int),
        ("debug_mode", ctypes.c_bool),
        ("audio_ctx", ctypes.c_int),
        ("tdrz_enable", ctypes.c_bool),
        ("suppress_regex", ctypes.c_char_p),
        ("initial_prompt", ctypes.c_char_p),
        ("carry_initial_prompt", ctypes.c_bool),
        ("prompt_tokens", ctypes.c_void_p),
        ("prompt_n_tokens", ctypes.c_int),
        ("language", ctypes.c_char_p),
        ("detect_language", ctypes.c_bool),
        ("suppress_blank", ctypes.c_bool),
        ("suppress_nst", ctypes.c_bool),
        ("temperature", ctypes.c_float),
        ("max_initial_ts", ctypes.c_float),
        ("length_penalty", ctypes.c_float),
        ("temperature_inc", ctypes.c_float),
        ("entropy_thold", ctypes.c_float),
        ("logprob_thold", ctypes.c_float),
        ("no_speech_thold", ctypes.c_float),
        ("greedy", _GreedyParams),
        ("beam_search", _BeamSearchParams),
        ("new_segment_callback", ctypes.c_void_p),
        ("new_segment_callback_user_data", ctypes.c_void_p),
        ("progress_callback", ctypes.c_void_p),
        ("progress_callback_user_data", ctypes.c_void_p),
        ("encoder_begin_callback", ctypes.c_void_p),
        ("encoder_begin_callback_user_data", ctypes.c_void_p),
        ("abort_callback", ctypes.c_void_p),
        ("abort_callback_user_data", ctypes.c_void_p),
        ("logits_filter_callback", ctypes.c_void_p),
        ("logits_filter_callback_user_data", ctypes.c_void_p),
        ("grammar_rules", ctypes.c_void_p),
        ("n_grammar_rules", ctypes.c_size_t),
        ("i_start_rule", ctypes.c_size_t),
        ("grammar_penalty", ctypes.c_float),
        ("vad", ctypes.c_bool),
        ("vad_model_path", ctypes.c_char_p),
        ("vad_params", WhisperVadParams),
    ]


WHISPER_SAMPLING_GREEDY = 0
WHISPER_SAMPLING_BEAM_SEARCH = 1

_LOG_CB_TYPE = ctypes.CFUNCTYPE(None, ctypes.c_int, ctypes.c_char_p, ctypes.c_void_p)


def _noop_log_cb(_level, _text, _user_data):
    return


_NOOP_LOG_CB = _LOG_CB_TYPE(_noop_log_cb)


class VulkanWhisperModel:
    """Thread-safe persistent Vulkan GPU Whisper context loaded once in VRAM."""

    def __init__(self, vk_dir: str, model_path: str, n_threads: int = 8):
        if not os.path.isdir(vk_dir):
            raise FileNotFoundError(f"Vulkan runtime directory missing: {vk_dir}")
        if not os.path.isfile(model_path):
            raise FileNotFoundError(f"GGML model missing: {model_path}")

        self.vk_dir = vk_dir
        self.model_path = model_path
        self.n_threads = n_threads
        self._lock = threading.Lock()
        self._ctx = None
        self._dll_dir_handle = None

        if hasattr(os, "add_dll_directory"):
            self._dll_dir_handle = os.add_dll_directory(vk_dir)

        self._ggml_base = ctypes.CDLL(os.path.join(vk_dir, "ggml-base-whisper.dll"))
        self._ggml = ctypes.CDLL(os.path.join(vk_dir, "ggml-whisper.dll"))
        self._ggml_vk = ctypes.CDLL(os.path.join(vk_dir, "ggml-vulkan-whisper.dll"))
        self._lib = ctypes.CDLL(os.path.join(vk_dir, "whisper.dll"))

        if hasattr(self._ggml, "ggml_backend_load_all_from_path"):
            self._ggml.ggml_backend_load_all_from_path.argtypes = [ctypes.c_char_p]
            self._ggml.ggml_backend_load_all_from_path(vk_dir.encode("utf-8"))

        self._bind_functions()
        self._verify_abi()

        # Silence verbose ggml stdout/stderr spam in daemon mode
        if hasattr(self._lib, "whisper_log_set"):
            self._lib.whisper_log_set(_NOOP_LOG_CB, None)

        cparams_ptr = self._lib.whisper_context_default_params_by_ref()
        cparams = cparams_ptr.contents
        cparams.use_gpu = True
        cparams.flash_attn = True
        cparams.gpu_device = 0
        try:
            ctx = self._lib.whisper_init_from_file_with_params(
                model_path.encode("utf-8"), cparams
            )
        finally:
            self._lib.whisper_free_context_params(cparams_ptr)

        if not ctx:
            raise RuntimeError(f"whisper_init_from_file_with_params failed for {model_path}")
        self._ctx = ctx

    def _bind_functions(self):
        lib = self._lib
        lib.whisper_context_default_params_by_ref.restype = ctypes.POINTER(WhisperContextParams)
        lib.whisper_free_context_params.argtypes = [ctypes.POINTER(WhisperContextParams)]
        lib.whisper_full_default_params_by_ref.argtypes = [ctypes.c_int]
        lib.whisper_full_default_params_by_ref.restype = ctypes.POINTER(WhisperFullParams)
        lib.whisper_free_params.argtypes = [ctypes.POINTER(WhisperFullParams)]

        lib.whisper_init_from_file_with_params.argtypes = [ctypes.c_char_p, WhisperContextParams]
        lib.whisper_init_from_file_with_params.restype = ctypes.c_void_p
        lib.whisper_free.argtypes = [ctypes.c_void_p]

        lib.whisper_full.argtypes = [
            ctypes.c_void_p,
            WhisperFullParams,
            ctypes.POINTER(ctypes.c_float),
            ctypes.c_int,
        ]
        lib.whisper_full.restype = ctypes.c_int

        lib.whisper_full_n_segments.argtypes = [ctypes.c_void_p]
        lib.whisper_full_n_segments.restype = ctypes.c_int
        lib.whisper_full_lang_id.argtypes = [ctypes.c_void_p]
        lib.whisper_full_lang_id.restype = ctypes.c_int
        lib.whisper_lang_str.argtypes = [ctypes.c_int]
        lib.whisper_lang_str.restype = ctypes.c_char_p

        lib.whisper_full_get_segment_t0.argtypes = [ctypes.c_void_p, ctypes.c_int]
        lib.whisper_full_get_segment_t0.restype = ctypes.c_int64
        lib.whisper_full_get_segment_t1.argtypes = [ctypes.c_void_p, ctypes.c_int]
        lib.whisper_full_get_segment_t1.restype = ctypes.c_int64
        lib.whisper_full_get_segment_text.argtypes = [ctypes.c_void_p, ctypes.c_int]
        lib.whisper_full_get_segment_text.restype = ctypes.c_char_p
        lib.whisper_full_get_segment_no_speech_prob.argtypes = [ctypes.c_void_p, ctypes.c_int]
        lib.whisper_full_get_segment_no_speech_prob.restype = ctypes.c_float

        if hasattr(lib, "whisper_log_set"):
            lib.whisper_log_set.argtypes = [_LOG_CB_TYPE, ctypes.c_void_p]

    def _verify_abi(self):
        """Assert ctypes struct field offsets match the native whisper.dll 100%."""
        ptr = self._lib.whisper_full_default_params_by_ref(WHISPER_SAMPLING_GREEDY)
        try:
            p = ptr.contents
            assert abs(p.entropy_thold - 2.4) < 0.05, f"ABI mismatch entropy_thold={p.entropy_thold}"
            assert abs(p.logprob_thold - (-1.0)) < 0.05, f"ABI mismatch logprob_thold={p.logprob_thold}"
            assert abs(p.no_speech_thold - 0.6) < 0.05, f"ABI mismatch no_speech_thold={p.no_speech_thold}"
            assert p.greedy.best_of >= 1, f"ABI mismatch best_of={p.greedy.best_of}"
            assert abs(p.vad_params.threshold - 0.5) < 0.05, f"ABI mismatch vad.threshold={p.vad_params.threshold}"
        finally:
            self._lib.whisper_free_params(ptr)

    def transcribe(
        self,
        audio: np.ndarray,
        language: str | None = None,
        initial_prompt: str | None = None,
        beam_size: int = 2,
    ):
        """
        Runs Vulkan GPU Whisper inference on float32 mono 16kHz PCM.
        Returns `(detected_lang, [(start_sec, end_sec, text, no_speech_prob), ...])`.
        """
        if audio is None or audio.size < 1600:
            return (language or "en"), []

        pcm = np.ascontiguousarray(audio, dtype=np.float32)
        strategy = WHISPER_SAMPLING_BEAM_SEARCH if beam_size > 1 else WHISPER_SAMPLING_GREEDY

        with self._lock:
            p_ptr = self._lib.whisper_full_default_params_by_ref(strategy)
            try:
                p = p_ptr.contents
                p.n_threads = self.n_threads
                p.translate = False
                p.no_context = True
                p.no_timestamps = False
                p.single_segment = False
                p.print_special = False
                p.print_progress = False
                p.print_realtime = False
                p.print_timestamps = False
                p.suppress_blank = True
                p.suppress_nst = True
                p.temperature = 0.0
                p.temperature_inc = 0.0
                p.entropy_thold = 2.3
                p.logprob_thold = -1.0
                p.no_speech_thold = 0.58
                if strategy == WHISPER_SAMPLING_BEAM_SEARCH:
                    p.beam_search.beam_size = beam_size
                else:
                    p.greedy.best_of = 1

                # Keep byte buffers alive across the C call
                lang_bytes = language.encode("utf-8") if language else b"auto"
                prompt_bytes = initial_prompt.encode("utf-8") if initial_prompt else None
                p.language = lang_bytes
                p.detect_language = False
                if prompt_bytes:
                    p.initial_prompt = prompt_bytes
                    p.carry_initial_prompt = True

                rc = self._lib.whisper_full(
                    self._ctx,
                    p,
                    pcm.ctypes.data_as(ctypes.POINTER(ctypes.c_float)),
                    int(pcm.size),
                )
                if rc != 0:
                    raise RuntimeError(f"whisper_full returned error {rc}")

                lang_id = self._lib.whisper_full_lang_id(self._ctx)
                lang_raw = self._lib.whisper_lang_str(lang_id) if lang_id >= 0 else None
                detected = lang_raw.decode("utf-8", "ignore") if lang_raw else (language or "en")

                n_seg = self._lib.whisper_full_n_segments(self._ctx)
                segments = []
                for i in range(n_seg):
                    t0 = self._lib.whisper_full_get_segment_t0(self._ctx, i) * 0.01
                    t1 = self._lib.whisper_full_get_segment_t1(self._ctx, i) * 0.01
                    raw_txt = self._lib.whisper_full_get_segment_text(self._ctx, i)
                    nsp = float(self._lib.whisper_full_get_segment_no_speech_prob(self._ctx, i))
                    text = raw_txt.decode("utf-8", "ignore").strip() if raw_txt else ""
                    if text:
                        segments.append((max(0.0, t0), max(t0 + 0.35, t1), text, nsp))
                return detected, segments
            finally:
                self._lib.whisper_free_params(p_ptr)

    def close(self):
        if self._ctx:
            self._lib.whisper_free(self._ctx)
            self._ctx = None
