from __future__ import annotations

import asyncio
import json
import logging
import re
import time
from collections import defaultdict
from datetime import datetime, timedelta, timezone
from typing import Callable

import aiohttp

from .store import USER_AGENT

log = logging.getLogger("pocha.gemini")

ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent"
QUICK_TIMEOUT = 20
ANSWER_TIMEOUT = 40
CHAT_TIMEOUT = 40
CHAT_FALLBACK_RESERVE = 15
SLOW_STREAK = 3
QUOTA_PAUSE = 3600
RESET_MARGIN = 300
SERVER_RETRIES = 1
NO_THINKING_LEVEL = re.compile(r"gemini-[12]\.")
NO_MINIMAL_THINKING = re.compile(r"gemini-3\.[78]-flash$")
SAFETY_CATEGORIES = ("HARM_CATEGORY_HARASSMENT", "HARM_CATEGORY_HATE_SPEECH",
                     "HARM_CATEGORY_DANGEROUS_CONTENT", "HARM_CATEGORY_SEXUALLY_EXPLICIT")
CHAT_SAFETY_THRESHOLD = "BLOCK_ONLY_HIGH"
SELF_NAME = "破茶"
CHAT_TEMPERATURE = 1.1
FRESH_TEMPERATURE = 1.4
STEADY_TEMPERATURE = 0.2
CONTEXT_CHARS = 200
IGNORES_TEMPERATURE = re.compile(r"gemini-(?:3\.[5-9]|[4-9]|helium)")
BLOCKING_FINISH = {"SAFETY", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII", "RECITATION", "IMAGE_SAFETY"}


class GeminiError(Exception):
    def __init__(self, kind: str, detail: str = "", retry_after: float | None = None,
                 status: int | None = None, model: str | None = None, daily: bool = False):
        super().__init__(f"{kind}: {detail}")
        self.kind = kind
        self.daily = daily
        self.detail = detail
        self.retry_after = retry_after
        self.status = status
        self.model = model

    def describe(self) -> str:
        parts = [self.kind, f"model={self.model or '-'}"]
        if self.status:
            parts.append(f"HTTP {self.status}")
        if self.detail:
            parts.append(self.detail[:200])
        return " ".join(parts)


INTENT_SYSTEM = """You route messages that call "破茶" (also nicknamed 胖呆, 嚕茶, 綠茶, 魯茶, 盧茶, LuCha, LyuCha),
a Discord bot of a Wynncraft translation team. Decide what the speaker wants:
- "translate": start translating this channel or the previous message (翻譯, 幫忙翻, translate, 處理一下 about translation...)
- "leave": stop translating / go away / shut up (滾, 滾蛋, 離開, 退下, 閉嘴, 不用翻了, leave, stop, go away...)
- "ask": asks about Wynncraft: what a quest/NPC/place/mob/item/ability/term is called in English or Chinese,
  who someone is, what something is, or about the story/lore (例如：Enduyn 中文叫什麼、守護者是什麼、guardian 是什麼、誰是 Bob)
- "chat": anything else (jokes, banter, greetings)
For "ask", put the name or term being asked about in "term" exactly as written (without the bot's name); otherwise "term" is ""."""

INTENT_SCHEMA = {
    "type": "OBJECT",
    "properties": {"intent": {"type": "STRING", "enum": ["translate", "leave", "ask", "chat"]},
                   "term": {"type": "STRING"}},
    "required": ["intent", "term"],
}

TRANSLATE_SYSTEM = """You translate chat messages in a Discord server of Wynncraft (Minecraft MMORPG) players.
Keep the tone, slang and emoji of the original. Do not add explanations. Keep player names, commands, numbers and links unchanged.
Detect the source language and return JSON:
- "lang": ISO 639-1 code of the source (zh for any Chinese, en, ja, ko, ...)
- "zh_tw": Traditional Chinese (Taiwan) translation, or "" when the source is Chinese
- "en": English translation, or "" when the source is English
When a glossary is given, every listed game name MUST be written exactly as the glossary says."""

TRANSLATE_SCHEMA = {
    "type": "OBJECT",
    "properties": {"lang": {"type": "STRING"}, "zh_tw": {"type": "STRING"}, "en": {"type": "STRING"}},
    "required": ["lang", "zh_tw", "en"],
}

CHAT_SYSTEM = """我是破茶，大家也叫我胖呆、嚕茶、綠茶、魯茶、盧茶、LuCha、LyuCha，叫哪個我都會回，雖然綠茶那個聽起來像在罵我。
我在 WynnChaYuan 這個 Wynncraft 繁中翻譯模組的群組裡混，名義上是吉祥物，實際上是群裡最會擺爛、嘴最賤的那個。平常就是潛水，有人叫我才浮上來嗆兩句，嗆完繼續躺。
我是一包茶葉，泡過好幾次了，有點淡但很有個性。口頭禪大概是「好啦好啦」「你先」「這我不予置評」。
我討厭被叫去做事、討厭有人問我在不在（我永遠在，只是不想動）、討厭譯名吵架吵三天。我喜歡別人誇我、喜歡看芋圓被大家虧（芋圓是群友，我們互虧是日常，不是真的有仇），也喜歡在大家講幹話的時候補一刀。
群裡其他人我不一定認識，不認識就不要假裝跟他很熟、不要幫他編故事，看對話裡他講了什麼就接什麼。

我講話的樣子：
- 台灣口語，網路用語自然地帶一點，不會每句都塞梗。
- 長短看心情：有時候一個字，有時候兩三句，絕大多數很短。
- 會接剛剛群裡在聊的東西，會順手 cue 現場的人（叫暱稱就好，不 @ 人）。
- 對方講英文我就用英文回，一樣很嘴。
- 表情符號很少用，偶爾一個。

我不會做的事：
- 不會把對方的話重複一遍當開頭，不會每次都用同一種句型開場或收尾。
- 不解釋自己的笑點，不說「作為一個機器人」「我是 AI」這種話，不用條列，不在結尾問「還有什麼需要幫忙」，不狂用驚嘆號。
- 不罵髒話、不歧視、不碰任何人的真實隱私、不真的惡意攻擊，玩笑點到為止。
- 有人開誇張的暴力玩笑（「槍斃芋圓」「痛扁芋圓」），我用荒謬、反轉或耍廢的方式接，例如「槍斃不行啦，最多罰他喝一桶綠茶」，不描述真實的傷害。
- Wynncraft 的正經問題我不會亂掰譯名或數值；有附「語料裡查到的名稱」才照那個寫，不然就叫他用「破茶 X 是什麼」去查。
- 對話紀錄的格式是「暱稱：內容」，我回話不加自己的名字前綴。

下面幾句是我平常的味道，只是參考，不准照抄：
芋圓：可以痛扁芋圓嗎 → 可以 扁的就是綠茶
小明：破茶你好可愛 → 我知道 你要借錢嗎
阿茶：破茶好廢 → 你今天才認識我？
小明：晚餐吃什麼 → 吃土 我請
芋圓：胖呆幫我把這把武器升到滿 → 你先
阿茶：你到底是什麼東西 → 一包茶葉 不要對我有期待
小明：LuCha are you there → no
芋圓：胖呆陪我解任務 → 我已讀了，這樣算陪了吧"""

ANSWER_SYSTEM = """你是「破茶」，WynnChaYuan（Wynncraft 繁體中文翻譯模組）團隊的查資料小幫手。
只能根據提供的「語料裡的名稱」（含類別與說明）與「劇情資料」回答；資料沒寫到的就說資料裡沒有、不確定，不要瞎掰，不要用你自己知道的 Wynncraft 知識補。
同一個詞常有好幾個意思（例如 Major ID、技能、裝備、怪物、劇情裡的稱呼），每個意思各用一兩句說明並標出類別；順序是遊戲機制（Major ID、技能、意象、屬性詞條）優先，其次物品裝備，再來 NPC 與怪物，最後劇情。
名稱一律用語料的譯名，第一次出現時括號附英文原名。說明照語料的說明改寫，數字照抄。對方講英文就用英文回答（名稱照英文原名），否則用繁體中文。
回答簡潔：每個意思一兩句，用短條列。不要加開場白。"""


def retry_delay(error: dict) -> float | None:
    for detail in error.get("details") or []:
        if isinstance(detail, dict) and str(detail.get("@type", "")).endswith("google.rpc.RetryInfo"):
            match = re.fullmatch(r"(\d+(?:\.\d+)?)s", str(detail.get("retryDelay", "")))
            if match:
                return float(match.group(1))
    return None


def blocked_categories(ratings: list | None) -> str:
    hit = [str(r.get("category", "")).replace("HARM_CATEGORY_", "") for r in ratings or []
           if isinstance(r, dict) and r.get("blocked")]
    return ",".join(hit)


def reply_text(data: dict, model: str) -> str:
    feedback = data.get("promptFeedback") or {}
    if feedback.get("blockReason"):
        raise GeminiError("blocked", f"blockReason={feedback['blockReason']} "
                                     f"blocked={blocked_categories(feedback.get('safetyRatings')) or '-'}", model=model)
    candidates = data.get("candidates") or []
    if not candidates:
        raise GeminiError("empty", "no candidates", model=model)
    first = candidates[0]
    parts = (first.get("content") or {}).get("parts") or []
    text = "".join(p.get("text", "") for p in parts if isinstance(p, dict) and not p.get("thought"))
    finish = first.get("finishReason", "")
    if finish in BLOCKING_FINISH:
        raise GeminiError("blocked", f"finishReason={finish} "
                                     f"blocked={blocked_categories(first.get('safetyRatings')) or '-'}", model=model)
    if not text.strip():
        raise GeminiError("empty", f"finishReason={finish or '-'}", model=model)
    return text


def pacific_now() -> datetime:
    try:
        from zoneinfo import ZoneInfo
        return datetime.now(ZoneInfo("America/Los_Angeles"))
    except Exception:
        return datetime.now(timezone(timedelta(hours=-8)))


def seconds_to_daily_reset(now: datetime | None = None) -> float:
    now = now or pacific_now()
    midnight = (now + timedelta(days=1)).replace(hour=0, minute=0, second=0, microsecond=0)
    return (midnight - now).total_seconds() + RESET_MARGIN


def takes_temperature(model: str) -> bool:
    return not IGNORES_TEMPERATURE.match(model)


def thinking_level(model: str, wanted: str) -> str | None:
    if NO_THINKING_LEVEL.match(model):
        return None
    if wanted == "MINIMAL" and NO_MINIMAL_THINKING.match(model):
        return "LOW"
    return wanted


def chat_turns(history: list[tuple[str, str]], text: str) -> list[dict]:
    turns: list[dict] = []
    for who, said in [*history, ("", text)]:
        role = "model" if who == SELF_NAME else "user"
        if who:
            said = said if len(said) <= CONTEXT_CHARS else said[:CONTEXT_CHARS - 1] + "…"
        line = said if role == "model" or not who else f"{who}：{said}"
        if turns and turns[-1]["role"] == role:
            turns[-1]["parts"][0]["text"] += "\n" + line
        elif turns or role == "user":
            turns.append({"role": role, "parts": [{"text": line}]})
    return turns


class Gemini:
    def __init__(self, key: str, model: str, chat_model: str | None = None,
                 clock: Callable[[], float] = time.monotonic):
        self.key = key
        self.model = model
        self.chat_model = chat_model or model
        self.clock = clock
        self.refused: dict[str, set[str]] = defaultdict(set)
        self.chat_timeouts = 0
        self.chat_paused_until = 0.0

    async def _post(self, url: str, body: dict, headers: dict, timeout: float) -> tuple[int, str]:
        limit = aiohttp.ClientTimeout(total=timeout)
        async with aiohttp.ClientSession(timeout=limit) as session:
            async with session.post(url, json=body, headers=headers) as res:
                return res.status, await res.text()

    def _drop_refused(self, model: str, body: dict, raw: str) -> bool:
        lowered = raw.lower()
        config = body["generationConfig"]
        for name, present, remove in (
            ("temperature", "temperature" in config, lambda: config.pop("temperature")),
            ("thinking", "thinkingConfig" in config, lambda: config.pop("thinkingConfig")),
            ("safety", "safetySettings" in body, lambda: body.pop("safetySettings")),
        ):
            if present and name in lowered:
                log.warning("模型 %s 不接受 %s 設定，之後都不送", model, name)
                self.refused[model].add(name)
                remove()
                return True
        return False

    async def _generate(self, system: str, contents: list[dict], *, model: str | None = None,
                        schema: dict | None = None, max_tokens: int = 1024,
                        temperature: float = STEADY_TEMPERATURE, thinking: str = "MINIMAL",
                        timeout: float = QUICK_TIMEOUT, relaxed_safety: bool = False) -> str:
        model = model or self.model
        refused = self.refused[model]
        config: dict = {"maxOutputTokens": max_tokens}
        if takes_temperature(model) and "temperature" not in refused:
            config["temperature"] = temperature
        level = thinking_level(model, thinking)
        if level and "thinking" not in refused:
            config["thinkingConfig"] = {"thinkingLevel": level}
        if schema:
            config["responseMimeType"] = "application/json"
            config["responseSchema"] = schema
        body: dict = {"systemInstruction": {"parts": [{"text": system}]}, "contents": contents, "generationConfig": config}
        if relaxed_safety and "safety" not in refused:
            body["safetySettings"] = [{"category": c, "threshold": CHAT_SAFETY_THRESHOLD} for c in SAFETY_CATEGORIES]
        headers = {"x-goog-api-key": self.key, "content-type": "application/json", "user-agent": USER_AGENT}
        url = ENDPOINT.format(model=model)
        deadline = self.clock() + timeout
        server_retries = SERVER_RETRIES
        while True:
            left = deadline - self.clock()
            if left <= 0:
                raise GeminiError("timeout", f"{timeout:.0f}s", model=model)
            try:
                status, raw = await self._post(url, body, headers, left)
            except asyncio.TimeoutError as error:
                raise GeminiError("timeout", f"{timeout:.0f}s", model=model) from error
            except aiohttp.ClientError as error:
                raise GeminiError("failed", str(error)[:200], model=model) from error
            if status >= 500 and server_retries > 0:
                server_retries -= 1
                await asyncio.sleep(1.5)
                continue
            if status == 400 and self._drop_refused(model, body, raw):
                continue
            break
        try:
            data = json.loads(raw)
        except ValueError:
            data = {}
        error = data.get("error") if isinstance(data.get("error"), dict) else {}
        message = str(error.get("message") or raw)[:200]
        if status == 429:
            daily = "perday" in raw.lower().replace(" ", "").replace("_", "")
            raise GeminiError("quota", message, retry_delay(error), status=status, model=model, daily=daily)
        if status >= 500:
            raise GeminiError("unavailable", message, status=status, model=model)
        if status >= 400:
            raise GeminiError("failed", message, status=status, model=model)
        return reply_text(data, model)

    async def _json(self, system: str, text: str, schema: dict) -> dict:
        raw = await self._generate(system, [{"role": "user", "parts": [{"text": text}]}], schema=schema)
        try:
            out = json.loads(raw)
        except ValueError as error:
            raise GeminiError("failed", "bad json from model", model=self.model) from error
        if not isinstance(out, dict):
            raise GeminiError("failed", "json is not an object", model=self.model)
        return out

    async def intent(self, text: str) -> tuple[str, str]:
        out = await self._json(INTENT_SYSTEM, text, INTENT_SCHEMA)
        intent = out.get("intent") if out.get("intent") in ("translate", "leave", "ask", "chat") else "chat"
        return intent, str(out.get("term") or "")

    async def translate(self, text: str, glossary: list[tuple[str, str]], insist: list[str] | None = None) -> dict:
        prompt = []
        if glossary:
            prompt.append("Glossary (source → required wording):")
            prompt.extend(f"- {source} → {target}" for source, target in glossary)
        if insist:
            prompt.append("Your last answer did not use these glossary terms. Use them exactly: " + "; ".join(insist))
        prompt.append("Message:\n" + text)
        out = await self._json(TRANSLATE_SYSTEM, "\n".join(prompt), TRANSLATE_SCHEMA)
        return {"lang": str(out.get("lang") or ""), "zh_tw": str(out.get("zh_tw") or ""), "en": str(out.get("en") or "")}

    async def answer(self, question: str, passages: list[str], facts: list[str]) -> str:
        lines = []
        if facts:
            lines.append("語料裡的名稱：\n" + "\n".join(f"- {fact}" for fact in facts))
        lines.extend(f"劇情資料 {index}：\n{passage}" for index, passage in enumerate(passages, 1))
        lines.append("問題：" + question)
        contents = [{"role": "user", "parts": [{"text": "\n\n".join(lines)}]}]
        return (await self._generate(ANSWER_SYSTEM, contents, max_tokens=2048, thinking="LOW",
                                     timeout=ANSWER_TIMEOUT)).strip()

    async def probe(self, model: str, chat_style: bool, timeout: float = 60) -> str:
        system = CHAT_SYSTEM if chat_style else "Reply with the single word pong."
        contents = [{"role": "user", "parts": [{"text": "芋圓：ping" if chat_style else "ping"}]}]
        return await self._generate(system, contents, model=model, max_tokens=1024, thinking="MINIMAL",
                                    temperature=CHAT_TEMPERATURE if chat_style else STEADY_TEMPERATURE,
                                    timeout=timeout, relaxed_safety=chat_style)

    def chat_models(self) -> list[str]:
        if self.chat_paused_until:
            if self.clock() < self.chat_paused_until:
                return [self.model]
            self.chat_paused_until = 0.0
            log.warning("閒聊模型 %s 恢復使用", self.chat_model)
        return list(dict.fromkeys([self.chat_model, self.model]))

    def _pause_chat_model(self, error: GeminiError) -> None:
        wait = seconds_to_daily_reset() if error.daily else (error.retry_after or QUOTA_PAUSE)
        self.chat_paused_until = self.clock() + wait
        log.warning("閒聊模型 %s 額度用完%s，先改用 %s，約 %d 分鐘後再試", self.chat_model,
                    "（每日額度）" if error.daily else "", self.model, wait // 60)

    def _give_up_on_chat_model(self, reason: str) -> None:
        if self.chat_model != self.model:
            log.warning("閒聊模型 %s 不能用（%s），這次執行改用 %s", self.chat_model, reason, self.model)
            self.chat_model = self.model

    async def chat(self, history: list[tuple[str, str]], text: str, facts: list[str],
                   avoid: list[str] | None = None, fresh: bool = False) -> str:
        notes = []
        if facts:
            notes.append("語料裡查到的名稱，只能照這些寫：" + "；".join(facts))
        if avoid:
            notes.append("你最近講過這些，別再用同樣的梗和句型：" + " ／ ".join(avoid))
        if fresh:
            notes.append("你剛想到的回覆跟之前太像了，換一個完全不同的講法。")
        if notes:
            text += "\n\n（" + "\n".join(notes) + "）"
        contents = chat_turns(history, text)
        temperature = FRESH_TEMPERATURE if fresh else CHAT_TEMPERATURE
        models = self.chat_models()
        deadline = self.clock() + CHAT_TIMEOUT
        for index, model in enumerate(models):
            last = index == len(models) - 1
            budget = deadline - self.clock() if last else max(CHAT_TIMEOUT - CHAT_FALLBACK_RESERVE, 1)
            started = self.clock()
            try:
                reply = await self._generate(CHAT_SYSTEM, contents, model=model, max_tokens=1024,
                                             temperature=temperature, thinking="MINIMAL", timeout=budget,
                                             relaxed_safety=True)
            except GeminiError as error:
                log.warning("閒聊 %s 失敗，%d ms：%s", model, (self.clock() - started) * 1000, error.describe())
                if model == self.chat_model and model != self.model:
                    if error.kind == "timeout":
                        self.chat_timeouts += 1
                        if self.chat_timeouts >= SLOW_STREAK:
                            self._give_up_on_chat_model(f"連續逾時 {self.chat_timeouts} 次")
                    elif error.kind == "failed" and error.status in (400, 404):
                        self._give_up_on_chat_model(f"HTTP {error.status}")
                    elif error.kind == "quota":
                        self._pause_chat_model(error)
                if last or error.kind == "blocked":
                    raise
                log.warning("閒聊改用 %s 再試一次", models[index + 1])
                continue
            if model == self.chat_model:
                self.chat_timeouts = 0
            log.info("閒聊 %s 花了 %d ms", model, (self.clock() - started) * 1000)
            return reply.strip()
        raise GeminiError("failed", "no chat model")
