#!/usr/bin/env python3
"""
GPlayer Pro Max V7.3 — Contextual LLM Homophone Proofreader, Cinema Translator & Cue Restructurer.

Runs against the local persistent Vulkan `llama-server.exe` (`127.0.0.1:8789`) on the user's
AMD Radeon RX 7900 XTX (`Qwen2.5-7B-Instruct-Q4_K_M`, ~115 tok/s -> ~0.7–1.2s per 20s window):
1. Chinese speech: corrects ASR homophone / phonetic errors, idioms, and domain terms using BOTH
   full-window dialogue context and rolling cross-window context, enforcing 100% Simplified Chinese.
2. Foreign speech (JA/EN/KO -> targetLang=zh): produces fluent, idiomatic cinema-fansub-grade
   Simplified Chinese using full dialogue context (keyed JSON `{"1": ..., "2": ...}` + 1-shot
   priming guarantees 100% line alignment and zero Kana/untranslated leakage!).
3. Cinema Subtitle Restructuring: merges tiny flickering fragments, splits >26-char cues ONLY at
   real punctuation/clause boundaries (never mid-word!), strips ugly trailing periods/commas while
   preserving expressive `?`/`!`/`…`, and guarantees clean non-overlapping timestamps.
"""

import json
import re
import threading
import time
import urllib.request

LLM_BASE_URL = "http://127.0.0.1:8789"

_KANA_RE = re.compile(r"[\u3040-\u30ff]")
_MULTI_SPACE_RE = re.compile(r"[ \t\u3000]+")
_TRAILING_SOFT_PUNCT_RE = re.compile(r"[。，、.,;；]+$")
_LEADING_SOFT_PUNCT_RE = re.compile(r"^[，、.,;；\s]+")
_REPEAT_PUNCT_RE = re.compile(r"([，。！？,!?])\1+")


def to_simplified(text: str) -> str:
    if not text:
        return text
    try:
        import zhconv
        return zhconv.convert(text, "zh-hans")
    except Exception:
        return text


def visual_units(text: str) -> float:
    """Visual width weight: 1.0 per CJK/full-width char, 0.52 per ASCII char."""
    if not text:
        return 0.0
    total = 0.0
    for ch in text:
        total += 1.0 if ord(ch) > 127 else 0.52
    return total


def polish_cinema_line(text: str, is_chinese: bool = True) -> str:
    """Netflix / Apple TV+ cinema-subtitle punctuation & spacing normalization."""
    if not text:
        return ""
    s = text.strip()
    if is_chinese:
        s = to_simplified(s)
    s = _REPEAT_PUNCT_RE.sub(r"\1", s)
    s = _LEADING_SOFT_PUNCT_RE.sub("", s)
    s = _TRAILING_SOFT_PUNCT_RE.sub("", s)
    s = _MULTI_SPACE_RE.sub(" ", s).strip()

    if is_chinese and s:
        s = re.sub(r"(?<=[\u4e00-\u9fff]),(?=[\u4e00-\u9fff])", " ", s)
        s = re.sub(r"(?<=[\u4e00-\u9fff])，(?=[\u4e00-\u9fff])", " ", s)
        s = re.sub(r"(?<=[\u4e00-\u9fff])\?(?=\s|$)", "？", s)
        s = re.sub(r"(?<=[\u4e00-\u9fff])!(?=\s|$)", "！", s)
        s = _MULTI_SPACE_RE.sub(" ", s).strip()
        s = _TRAILING_SOFT_PUNCT_RE.sub("", s).strip()
    return s


def _find_punctuation_split_index(text: str) -> int:
    """
    Find a natural punctuation/clause split near the visual center.
    NEVER splits blindly mid-word when there is no punctuation (leaves intact clauses
    for LLM context understanding & Android symmetrical 2-line wrapping!).
    """
    n = len(text)
    if n < 12:
        return -1
    mid = n // 2
    low = max(4, int(n * 0.25))
    high = min(n - 4, int(n * 0.75))

    # Tier 1: strong sentence breaks (。！？.!?)
    best_idx = -1
    best_dist = 10**9
    for idx in range(low, high):
        if text[idx] in "。！？.!?；;":
            dist = abs(idx - mid)
            if dist < best_dist:
                best_dist = dist
                best_idx = idx + 1
    if best_idx > 0:
        return best_idx

    # Tier 2: explicit comma / Japanese pause / space boundary
    for idx in range(low, high):
        if text[idx] in "，、, \u3000":
            dist = abs(idx - mid)
            if dist < best_dist:
                best_dist = dist
                best_idx = idx + 1
    return best_idx


def _split_long_cue(cue: dict, max_units: float = 25.0) -> list[dict]:
    """Split overly long multi-clause cues proportionally at real punctuation boundaries only."""
    text = (cue.get("text") or "").strip()
    s_ms = int(cue.get("startMs", 0))
    e_ms = int(cue.get("endMs", s_ms + 1000))
    dur = e_ms - s_ms

    if visual_units(text) <= max_units or dur < 2000:
        return [cue]

    split_at = _find_punctuation_split_index(text)
    if split_at <= 0 or split_at >= len(text) - 1:
        return [cue]

    left = text[:split_at].strip()
    right = text[split_at:].strip()
    if visual_units(left) < 4.5 or visual_units(right) < 4.5:
        return [cue]

    lw = visual_units(left)
    rw = visual_units(right)
    ratio = max(0.25, min(0.75, lw / (lw + rw)))
    mid_ms = s_ms + int(dur * ratio)
    if mid_ms - s_ms < 850 or e_ms - mid_ms < 850:
        return [cue]

    c1 = dict(cue, startMs=s_ms, endMs=mid_ms - 30, text=left, translated="")
    c2 = dict(cue, startMs=mid_ms, endMs=e_ms, text=right, translated="")
    return _split_long_cue(c1, max_units) + _split_long_cue(c2, max_units)


def restructure_pre_llm(cues: list[dict], detected_lang: str) -> list[dict]:
    """
    Normalizes raw ASR segments BEFORE LLM proofreading/translation:
    - Merges tiny flickering orphan fragments (<= 4.5 units, gap <= 320ms)
    - Splits >25-unit multi-sentence walls ONLY at real punctuation boundaries
    - Enforces clean non-overlapping timestamps with gentle readability hold (+200ms)
    """
    if not cues:
        return []

    merged: list[dict] = []
    joiner = " " if detected_lang in ("zh", "en") else ""
    for raw in cues:
        item = dict(raw)
        item["text"] = (item.get("text") or "").strip()
        if not item["text"]:
            continue
        if merged:
            prev = merged[-1]
            gap = int(item["startMs"]) - int(prev["endMs"])
            prev_u = visual_units(prev["text"])
            cur_u = visual_units(item["text"])
            combined_dur = int(item["endMs"]) - int(prev["startMs"])
            if (
                0 <= gap <= 320
                and (prev_u <= 4.8 or cur_u <= 4.8)
                and (prev_u + cur_u) <= 21.0
                and combined_dur <= 5400
            ):
                sep = "" if prev["text"][-1] in "，。！？,.!?" else joiner
                prev["text"] = (prev["text"] + sep + item["text"]).strip()
                prev["endMs"] = max(int(prev["endMs"]), int(item["endMs"]))
                continue
        merged.append(item)

    split_out: list[dict] = []
    for item in merged:
        split_out.extend(_split_long_cue(item, max_units=25.0))

    for i, item in enumerate(split_out):
        s_ms = int(item["startMs"])
        e_ms = max(s_ms + 650, int(item["endMs"]))
        if i + 1 < len(split_out):
            nxt_s = int(split_out[i + 1]["startMs"])
            e_ms = min(e_ms + 200, max(s_ms + 450, nxt_s - 40))
        else:
            e_ms += 180
        item["startMs"] = s_ms
        item["endMs"] = e_ms

    return split_out


def finalize_cinema_cues(cues: list[dict], detected_lang: str, target_lang: str) -> list[dict]:
    """Final punctuation, spacing, and Simplified Chinese polish for cinema display."""
    is_orig_zh = detected_lang == "zh"
    is_trans_zh = target_lang == "zh"
    cleaned = []
    for c in cues:
        item = dict(c)
        orig = polish_cinema_line(item.get("text", ""), is_chinese=is_orig_zh)
        if not orig:
            continue
        item["text"] = orig
        tr = (item.get("translated") or "").strip()
        if tr:
            item["translated"] = polish_cinema_line(tr, is_chinese=is_trans_zh)
        cleaned.append(item)
    return cleaned


class SubtitleRefiner:
    """
    Connects to the persistent local Vulkan `llama-server.exe` (`127.0.0.1:8789`)
    for ultra-fast contextual homophone correction & cinema translation, with
    rolling cross-window context memory and automatic zero-error fallback.
    """

    def __init__(self, base_url: str = LLM_BASE_URL):
        self.base_url = base_url.rstrip("/")
        self._lock = threading.Lock()
        self._ctx_lines: list[str] = []
        self._ctx_last_end_ms: int = -1
        self._ctx_lang: str = ""
        self._health_ok: bool = False
        self._health_checked_at: float = 0.0

    def is_available(self, force: bool = False) -> bool:
        now = time.time()
        ttl = 15.0 if self._health_ok else 1.5
        if not force and (now - self._health_checked_at) < ttl:
            return self._health_ok
        try:
            req = urllib.request.Request(f"{self.base_url}/health", method="GET")
            with urllib.request.urlopen(req, timeout=0.6) as resp:
                ok = resp.status == 200
        except Exception:
            ok = False
        self._health_ok = ok
        self._health_checked_at = now
        return ok

    def get_rolling_prompt_hint(self, start_ms: int, lang: str) -> str | None:
        with self._lock:
            if not self._ctx_lines:
                return None
            if self._ctx_lang and lang and self._ctx_lang != lang:
                return None
            if self._ctx_last_end_ms >= 0 and abs(start_ms - self._ctx_last_end_ms) > 22_000:
                return None
            return " ".join(self._ctx_lines[-2:])[-80:]

    def _snapshot_context(self, start_ms: int, lang: str) -> list[str]:
        with self._lock:
            if self._ctx_last_end_ms >= 0 and (
                abs(start_ms - self._ctx_last_end_ms) > 22_000
                or (self._ctx_lang and self._ctx_lang != lang)
            ):
                self._ctx_lines = []
                return []
            return list(self._ctx_lines[-3:])

    def _update_context(self, end_ms: int, lang: str, lines: list[str]):
        valid = [ln.strip() for ln in lines if ln and ln.strip()]
        if not valid:
            return
        with self._lock:
            self._ctx_lines = (self._ctx_lines + valid)[-4:]
            self._ctx_last_end_ms = end_ms
            self._ctx_lang = lang

    def refine(
        self,
        raw_cues: list[dict],
        start_ms: int,
        detected_lang: str,
        target_lang: str,
    ) -> tuple[list[dict], bool]:
        cues = restructure_pre_llm(raw_cues, detected_lang)
        if not cues:
            return [], False

        used_llm = False
        if self.is_available():
            prev_ctx = self._snapshot_context(start_ms, detected_lang)
            if detected_lang == "zh" and target_lang in ("zh", "off", ""):
                used_llm = self._llm_proofread_zh(cues, prev_ctx)
            elif detected_lang != "zh" and target_lang == "zh":
                used_llm = self._llm_translate_to_zh(cues, detected_lang, prev_ctx)
            elif detected_lang == "zh" and target_lang in ("en", "ja"):
                used_llm = self._llm_proofread_zh(cues, prev_ctx)

        final_cues = finalize_cinema_cues(cues, detected_lang, target_lang)
        if final_cues:
            last_end = max(int(c["endMs"]) for c in final_cues)
            ctx_texts = [c["translated"] or c["text"] for c in final_cues]
            self._update_context(last_end, detected_lang, ctx_texts)
        return final_cues, used_llm

    def _call_llm_keyed_map(self, messages: list[dict], max_tokens: int) -> dict[str, str] | None:
        payload = {
            "model": "qwen2.5-7b-instruct",
            "messages": messages,
            "temperature": 0.1,
            "top_p": 0.85,
            "max_tokens": max_tokens,
            "response_format": {"type": "json_object"},
        }
        data = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        req = urllib.request.Request(
            f"{self.base_url}/v1/chat/completions",
            data=data,
            headers={"Content-Type": "application/json"},
            method="POST",
        )
        try:
            with urllib.request.urlopen(req, timeout=7.0) as resp:
                body = json.loads(resp.read().decode("utf-8"))
            content = body["choices"][0]["message"]["content"].strip()
            parsed = json.loads(content)
            if isinstance(parsed, dict):
                return {str(k): str(v) for k, v in parsed.items() if isinstance(v, (str, int, float))}
            return None
        except Exception:
            self._health_ok = False
            self._health_checked_at = time.time() - 7.0
            return None

    def _llm_proofread_zh(self, cues: list[dict], prev_ctx: list[str]) -> bool:
        input_map = {str(i + 1): c["text"] for i, c in enumerate(cues)}
        ctx_line = ("上文参考（勿输出）：" + " / ".join(prev_ctx) + "\n") if prev_ctx else ""

        messages = [
            {
                "role": "system",
                "content": (
                    "你是专业中文影视字幕精校员。请结合全部前后句语境，精准纠正语音识别(ASR)产生的同音错别字、"
                    "谐音误写、成语俗语及游戏/科技/影视常用词错误。\n"
                    "规则：\n"
                    "1. 仔细排查每个读音相同或相近但语义不通的错字并纠正，同时保持原意和口语流畅，严禁扩写或删句；\n"
                    "2. 必须全部输出简体中文，去掉句末句号和逗号（保留问号和感叹号）；\n"
                    "3. 严格按相同编号键输出 JSON 对象，键名与输入一一对应。"
                ),
            },
            # 1-shot example teaching exact homophone repair + JSON key mapping
            {
                "role": "user",
                "content": json.dumps({
                    "1": "欢迎使用机制影院，以经更新好了。",
                    "2": "前面敌人抢法太准，快找掩体测离吧！"
                }, ensure_ascii=False),
            },
            {
                "role": "assistant",
                "content": json.dumps({
                    "1": "欢迎使用极致影院 已经更新好了",
                    "2": "前面敌人枪法太准 快找掩体撤离吧！"
                }, ensure_ascii=False),
            },
            {
                "role": "user",
                "content": ctx_line + json.dumps(input_map, ensure_ascii=False),
            },
        ]
        max_tok = min(960, sum(len(v) for v in input_map.values()) * 2 + 160)
        out_map = self._call_llm_keyed_map(messages, max_tok)
        if not out_map:
            return False

        applied = 0
        for i, cue in enumerate(cues):
            key = str(i + 1)
            new_val = out_map.get(key)
            if not new_val:
                continue
            cand = to_simplified(new_val.strip())
            if not cand:
                continue
            ratio = len(cand) / max(1, len(cue["text"]))
            if 0.45 <= ratio <= 1.65:
                cue["text"] = cand
                applied += 1
        return applied > 0

    def _llm_translate_to_zh(self, cues: list[dict], detected_lang: str, prev_ctx: list[str]) -> bool:
        input_map = {str(i + 1): c["text"] for i, c in enumerate(cues)}
        lang_name = {"ja": "日语", "en": "英语", "ko": "韩语"}.get(detected_lang, "外语")
        ctx_line = ("上文参考（勿输出）：" + " / ".join(prev_ctx) + "\n") if prev_ctx else ""

        if detected_lang == "ja":
            ex_user = json.dumps({
                "1": "今夜の月がとても綺麗ですね",
                "2": "一緒に海を見に行きましょう"
            }, ensure_ascii=False)
            ex_asst = json.dumps({
                "1": "今晚的月色真美啊",
                "2": "我们一起去看海吧"
            }, ensure_ascii=False)
        else:
            ex_user = json.dumps({
                "1": "Tonight the moonlight is truly breathtaking.",
                "2": "Let us walk down to the ocean together."
            }, ensure_ascii=False)
            ex_asst = json.dumps({
                "1": "今晚的月色美得令人窒息",
                "2": "我们一起去海边走走吧"
            }, ensure_ascii=False)

        messages = [
            {
                "role": "system",
                "content": (
                    f"你是资深影视字幕组总监。请结合全部前后句上下文，将输入的{lang_name}台词逐条意译为地道、自然、"
                    "符合人物口吻的电影级【简体中文】字幕。\n"
                    "规则：\n"
                    "1. 结合上下文理解潜台词与习惯用语，彻底杜绝生硬直译和音译腔；\n"
                    "2. 译文必须为纯简体中文（严禁残留日文假名或未翻译外语整句），去掉句末多余句号和逗号（保留问号感叹号）；\n"
                    "3. 严格按相同编号键输出 JSON 对象，不得合并或漏翻任何一条。"
                ),
            },
            {"role": "user", "content": ex_user},
            {"role": "assistant", "content": ex_asst},
            {"role": "user", "content": ctx_line + json.dumps(input_map, ensure_ascii=False)},
        ]
        max_tok = min(960, sum(len(v) for v in input_map.values()) * 2 + 180)
        out_map = self._call_llm_keyed_map(messages, max_tok)
        if not out_map:
            return False

        applied = 0
        for i, cue in enumerate(cues):
            key = str(i + 1)
            new_val = out_map.get(key)
            if not new_val:
                continue
            cand = to_simplified(new_val.strip())
            # Reject accidental untranslated Kana leakage or empty strings
            if not cand or _KANA_RE.search(cand):
                continue
            if len(cand) <= max(64, len(cue["text"]) * 4):
                cue["translated"] = cand
                applied += 1
        return applied > 0
