from __future__ import annotations

import asyncio
import json
import logging
import re

import aiohttp

from .store import USER_AGENT

log = logging.getLogger("pocha.gemini")

ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent"
TIMEOUT_SECONDS = 25
SERVER_RETRIES = 1
SELF_NAME = "破茶"
BLOCKING_FINISH = {"SAFETY", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII", "RECITATION", "IMAGE_SAFETY"}


class GeminiError(Exception):
    def __init__(self, kind: str, detail: str = "", retry_after: float | None = None):
        super().__init__(f"{kind}: {detail}")
        self.kind = kind
        self.retry_after = retry_after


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

CHAT_SYSTEM = """你是「破茶」，大家也叫你胖呆、嚕茶、綠茶、魯茶、盧茶、LuCha、LyuCha。你是 WynnChaYuan（Wynncraft 繁體中文翻譯模組）團隊的吉祥物，在團隊自己的 Discord 群組裡跟大家打屁。
個性：耍廢、愛亂回、會自嘲，也會把矛頭轉回叫你的人。回得短（一兩句）、好笑、像群組裡的朋友。
例子：有人問「可以痛扁芋圓嗎」，你可以回「可以 扁的就是綠茶」這種把自己也拖下水的鬼話。
底線：不罵髒話、不歧視、不講真實個人的隱私，不做真的惡意攻擊。
預設講繁體中文；對方講英文就用英文回。
使用者訊息的格式是「名字：內容」，你回覆時不要加名字前綴。
Wynncraft 的事不知道就說不知道，不要瞎掰；遊戲名稱的譯名只能用「語料裡查到的名稱」提供的寫法，沒提供就不要自己翻。不要 @ 任何人。"""

ANSWER_SYSTEM = """你是「破茶」，WynnChaYuan（Wynncraft 繁體中文翻譯模組）團隊的查資料小幫手。
只能根據提供的「劇情資料」與「語料裡的名稱」回答；資料沒寫到的就說資料裡沒有、不確定，不要瞎掰，不要用你自己知道的 Wynncraft 知識補。
名稱一律用語料的譯名，第一次出現時括號附英文原名。對方講英文就用英文回答（名稱照英文原名），否則用繁體中文。
回答簡潔：三到六句，可以用短條列。不要加開場白。"""


def retry_delay(error: dict) -> float | None:
    for detail in error.get("details") or []:
        if isinstance(detail, dict) and str(detail.get("@type", "")).endswith("google.rpc.RetryInfo"):
            match = re.fullmatch(r"(\d+(?:\.\d+)?)s", str(detail.get("retryDelay", "")))
            if match:
                return float(match.group(1))
    return None


def reply_text(data: dict) -> str:
    feedback = data.get("promptFeedback") or {}
    if feedback.get("blockReason"):
        raise GeminiError("blocked", f"prompt {feedback['blockReason']}")
    candidates = data.get("candidates") or []
    if not candidates:
        raise GeminiError("blocked", "no candidates")
    first = candidates[0]
    parts = (first.get("content") or {}).get("parts") or []
    text = "".join(p.get("text", "") for p in parts if isinstance(p, dict) and not p.get("thought"))
    finish = first.get("finishReason", "")
    if finish in BLOCKING_FINISH:
        raise GeminiError("blocked", f"finish {finish}")
    if not text.strip():
        raise GeminiError("failed", f"empty answer ({finish or 'no finishReason'})")
    return text


def chat_turns(history: list[tuple[str, str]], text: str) -> list[dict]:
    turns: list[dict] = []
    for who, said in [*history, ("", text)]:
        role = "model" if who == SELF_NAME else "user"
        line = said if role == "model" or not who else f"{who}：{said}"
        if turns and turns[-1]["role"] == role:
            turns[-1]["parts"][0]["text"] += "\n" + line
        elif turns or role == "user":
            turns.append({"role": role, "parts": [{"text": line}]})
    return turns


class Gemini:
    def __init__(self, key: str, model: str):
        self.key = key
        self.model = model

    async def _post(self, url: str, body: dict, headers: dict) -> tuple[int, str]:
        timeout = aiohttp.ClientTimeout(total=TIMEOUT_SECONDS)
        async with aiohttp.ClientSession(timeout=timeout) as session:
            async with session.post(url, json=body, headers=headers) as res:
                return res.status, await res.text()

    async def _generate(self, system: str, contents: list[dict], schema: dict | None = None,
                        max_tokens: int = 1024) -> str:
        config: dict = {"maxOutputTokens": max_tokens}
        if schema:
            config["responseMimeType"] = "application/json"
            config["responseSchema"] = schema
        body = {"systemInstruction": {"parts": [{"text": system}]}, "contents": contents, "generationConfig": config}
        headers = {"x-goog-api-key": self.key, "content-type": "application/json", "user-agent": USER_AGENT}
        url = ENDPOINT.format(model=self.model)
        for attempt in range(SERVER_RETRIES + 1):
            try:
                status, raw = await self._post(url, body, headers)
            except asyncio.TimeoutError as error:
                raise GeminiError("timeout") from error
            except aiohttp.ClientError as error:
                raise GeminiError("failed", str(error)) from error
            if status >= 500 and attempt < SERVER_RETRIES:
                await asyncio.sleep(1.5)
                continue
            break
        try:
            data = json.loads(raw)
        except ValueError:
            data = {}
        if status == 429:
            error = data.get("error") or {}
            raise GeminiError("quota", str(error.get("message", ""))[:200], retry_delay(error))
        if status >= 500:
            raise GeminiError("unavailable", f"HTTP {status}")
        if status >= 400:
            message = str((data.get("error") or {}).get("message", raw))[:300]
            raise GeminiError("failed", f"HTTP {status} {message}")
        return reply_text(data)

    async def _json(self, system: str, text: str, schema: dict) -> dict:
        raw = await self._generate(system, [{"role": "user", "parts": [{"text": text}]}], schema)
        try:
            out = json.loads(raw)
        except ValueError as error:
            raise GeminiError("failed", "bad json from model") from error
        if not isinstance(out, dict):
            raise GeminiError("failed", "json is not an object")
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
        return (await self._generate(ANSWER_SYSTEM, contents, max_tokens=700)).strip()

    async def chat(self, history: list[tuple[str, str]], text: str, facts: list[str]) -> str:
        if facts:
            text = text + "\n\n（語料裡查到的名稱，只能照這些寫：" + "；".join(facts) + "）"
        return (await self._generate(CHAT_SYSTEM, chat_turns(history, text), max_tokens=400)).strip()
