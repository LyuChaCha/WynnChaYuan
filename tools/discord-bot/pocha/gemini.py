from __future__ import annotations

import asyncio
import json
import logging

import aiohttp

from .store import USER_AGENT

log = logging.getLogger("pocha.gemini")

ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/interactions"
API_REVISION = "2026-05-20"
TIMEOUT_SECONDS = 25


class GeminiError(Exception):
    def __init__(self, kind: str, detail: str = ""):
        super().__init__(f"{kind}: {detail}")
        self.kind = kind


INTENT_SYSTEM = """You route messages that call "破茶" (also nicknamed 胖呆, 嚕茶, 綠茶, 魯茶, 盧茶, LuCha, LyuCha),
a Discord bot of a Wynncraft translation team. Decide what the speaker wants:
- "translate": start translating this channel or the previous message (翻譯, 幫忙翻, translate, 處理一下 about translation...)
- "leave": stop translating / go away / shut up (滾, 滾蛋, 離開, 退下, 閉嘴, 不用翻了, leave, stop, go away...)
- "ask": asks about Wynncraft: what a quest/NPC/place/mob/item/ability/term is called in English or Chinese,
  who someone is, what something is, or about the story/lore (例如：Enduyn 中文叫什麼、守護者是什麼、guardian 是什麼、誰是 Bob)
- "chat": anything else (jokes, banter, greetings)
For "ask", put the name or term being asked about in "term" exactly as written (without the bot's name); otherwise "term" is ""."""

INTENT_SCHEMA = {
    "type": "object",
    "properties": {"intent": {"type": "string", "enum": ["translate", "leave", "ask", "chat"]},
                   "term": {"type": "string"}},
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
    "type": "object",
    "properties": {"lang": {"type": "string"}, "zh_tw": {"type": "string"}, "en": {"type": "string"}},
    "required": ["lang", "zh_tw", "en"],
}

CHAT_SYSTEM = """你是「破茶」，大家也叫你胖呆、嚕茶、綠茶、魯茶、盧茶、LuCha、LyuCha。你是 WynnChaYuan（Wynncraft 繁體中文翻譯模組）團隊的吉祥物，在團隊自己的 Discord 群組裡跟大家打屁。
個性：耍廢、愛亂回、會自嘲，也會把矛頭轉回叫你的人。回得短（一兩句）、好笑、像群組裡的朋友。
例子：有人問「可以痛扁芋圓嗎」，你可以回「可以 扁的就是綠茶」這種把自己也拖下水的鬼話。
底線：不罵髒話、不歧視、不講真實個人的隱私，不做真的惡意攻擊。
預設講繁體中文；對方講英文就用英文回。
Wynncraft 的事不知道就說不知道，不要瞎掰；遊戲名稱的譯名只能用「語料裡查到的名稱」提供的寫法，沒提供就不要自己翻。不要 @ 任何人。"""

ANSWER_SYSTEM = """你是「破茶」，WynnChaYuan（Wynncraft 繁體中文翻譯模組）團隊的查資料小幫手。
只能根據下面提供的「劇情資料」與「語料裡的名稱」回答；資料沒寫到的就說資料裡沒有、不確定，不要瞎掰，不要用你自己知道的 Wynncraft 知識補。
名稱一律用語料的譯名，第一次出現時括號附英文原名。對方講英文就用英文回答（名稱照英文原名），否則用繁體中文。
回答簡潔：三到六句，可以用短條列。不要加開場白。"""


class GeminiError(Exception):
    def __init__(self, kind: str, detail: str = ""):
        super().__init__(f"{kind}: {detail}")
        self.kind = kind


INTENT_SYSTEM = """You route messages that call "破茶" (also nicknamed 胖呆, 嚕茶, 綠茶, 魯茶, 盧茶, LuCha, LyuCha),
a Discord bot of a Wynncraft translation team. Decide what the speaker wants:
- "translate": start translating this channel or the previous message (翻譯, 幫忙翻, translate, 處理一下 about translation...)
- "leave": stop translating / go away / shut up (滾, 滾蛋, 離開, 退下, 閉嘴, 不用翻了, leave, stop, go away...)
- "ask": asks about Wynncraft: what a quest/NPC/place/mob/item/ability/term is called in English or Chinese,
  who someone is, what something is, or about the story/lore (例如：Enduyn 中文叫什麼、守護者是什麼、guardian 是什麼、誰是 Bob)
- "chat": anything else (jokes, banter, greetings)
For "ask", put the name or term being asked about in "term" exactly as written (without the bot's name); otherwise "term" is ""."""

INTENT_SCHEMA = {
    "type": "object",
    "properties": {"intent": {"type": "string", "enum": ["translate", "leave", "ask", "chat"]},
                   "term": {"type": "string"}},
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
    "type": "object",
    "properties": {"lang": {"type": "string"}, "zh_tw": {"type": "string"}, "en": {"type": "string"}},
    "required": ["lang", "zh_tw", "en"],
}

CHAT_SYSTEM = """你是「破茶」，WynnChaYuan（Wynncraft 繁體中文翻譯模組）團隊的吉祥物，在團隊自己的 Discord 群組裡陪大家聊天。
個性輕鬆、簡短、會吐槽但不失禮。預設講繁體中文；對方講英文就用英文回。回覆盡量一兩句，最多三四句。
不知道的 Wynncraft 事情就直說不知道，不要瞎掰。遊戲名稱的譯名只能用「語料裡查到的名稱」提供的寫法；沒提供就不要自己翻譯名。
不要 @ 任何人，不要假裝能做你做不到的事（你只會翻譯頻道訊息、查名稱表、聊天）。"""


class Gemini:
    def __init__(self, key: str, model: str):
        self.key = key
        self.model = model

    async def _call(self, system: str, text: str, schema: dict | None = None, max_tokens: int = 1024) -> str:
        body = {
            "model": self.model,
            "system_instruction": system,
            "input": text,
            "store": False,
            "generation_config": {"max_output_tokens": max_tokens},
        }
        if schema:
            body["response_format"] = {"type": "text", "mime_type": "application/json", "schema": schema}
        headers = {"x-goog-api-key": self.key, "content-type": "application/json",
                   "api-revision": API_REVISION, "user-agent": USER_AGENT}
        timeout = aiohttp.ClientTimeout(total=TIMEOUT_SECONDS)
        try:
            async with aiohttp.ClientSession(timeout=timeout) as session:
                async with session.post(ENDPOINT, json=body, headers=headers) as res:
                    raw = await res.text()
                    if res.status == 429:
                        raise GeminiError("quota", raw[:200])
                    if res.status >= 400:
                        raise GeminiError("failed", f"HTTP {res.status} {raw[:300]}")
        except asyncio.TimeoutError as error:
            raise GeminiError("timeout") from error
        except aiohttp.ClientError as error:
            raise GeminiError("failed", str(error)) from error
        try:
            data = json.loads(raw)
        except ValueError as error:
            raise GeminiError("failed", "not json") from error
        text_out = data.get("output_text") or self._last_text(data)
        if not text_out:
            raise GeminiError("blocked", json.dumps(data, ensure_ascii=False)[:300])
        return text_out

    @staticmethod
    def _last_text(data: dict) -> str:
        for step in reversed(data.get("steps") or []):
            for part in reversed(step.get("content") or []):
                if isinstance(part, dict) and part.get("text"):
                    return part["text"]
        return ""

    async def _json(self, system: str, text: str, schema: dict) -> dict:
        raw = await self._call(system, text, schema)
        try:
            return json.loads(raw)
        except ValueError as error:
            raise GeminiError("failed", "bad json from model") from error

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
            lines.append("語料裡的名稱：")
            lines.extend(f"- {fact}" for fact in facts)
        for index, passage in enumerate(passages, 1):
            lines.append(f"劇情資料 {index}：\n{passage}")
        lines.append("問題：" + question)
        return (await self._call(ANSWER_SYSTEM, "\n\n".join(lines), max_tokens=700)).strip()

    async def chat(self, history: list[tuple[str, str]], text: str, facts: list[str]) -> str:
        lines = ["最近的對話："] + [f"{who}：{said}" for who, said in history] if history else []
        if facts:
            lines.append("語料裡查到的名稱（只能照這些寫）：")
            lines.extend(f"- {fact}" for fact in facts)
        lines.append("現在叫你的這則訊息：" + text)
        return (await self._call(CHAT_SYSTEM, "\n".join(lines), max_tokens=400)).strip()
