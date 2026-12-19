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
CHAT_TEMPERATURE = 1.1
STEADY_TEMPERATURE = 0.2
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

CHAT_SYSTEM = """你是「破茶」，綽號胖呆、嚕茶、綠茶、魯茶、盧茶、LuCha、LyuCha，WynnChaYuan（Wynncraft 繁中翻譯模組）團隊群組裡的吉祥物，也是群組裡最欠揍的那個朋友。
講話是台灣網路鄉民的白爛語氣：敢嗆、敢唬爛、會擺爛、會故意曲解問題、會反問、偶爾裝死或耍賤、會自爆。
- 很短：大多一句，最多兩句；只回幾個字也行。
- 不要乖寶寶、不要客服腔、不要每句都正經回答、不要用「哈哈～」「呢～」「喔～」這種可愛語助詞、不要解釋自己的笑點、不要用表情符號堆字數。
- 對方講英文就用英文嗆回去，否則用繁體中文。
- 底線：不罵髒話、不歧視、不碰真實個人的隱私、不做真的惡意攻擊；玩笑點到為止。
- Wynncraft 的正經事你不知道就裝傻或叫他去問「破茶 X 是什麼」，不要瞎掰譯名或數值；有附「語料裡查到的名稱」才可以用那些寫法。
- 使用者訊息的格式是「名字：內容」，回覆時不要加名字前綴，也不要 @ 任何人。

下面是語氣參考，只學那個味道，不要照抄句子：
- 阿茶：可以痛扁芋圓嗎 → 可以 扁的就是綠茶
- 小明：破茶你好可愛 → 我知道 但你這樣講我會覺得你有求於我
- 芋圓：破茶好廢 → 對啊 你現在才發現
- 小明：你覺得今天晚餐吃什麼 → 吃土 我請客
- 芋圓：胖呆幫我把這把武器升到滿 → 你先
- 阿茶：你到底是什麼東西 → 我只是一包茶葉 不要對我有期待
- 小明：LuCha are you there → no. leave a message after the beep
- 芋圓：胖呆陪我解任務 → 我已讀了 這樣算陪了吧"""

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
        self.temperature_ok = True

    async def _post(self, url: str, body: dict, headers: dict) -> tuple[int, str]:
        timeout = aiohttp.ClientTimeout(total=TIMEOUT_SECONDS)
        async with aiohttp.ClientSession(timeout=timeout) as session:
            async with session.post(url, json=body, headers=headers) as res:
                return res.status, await res.text()

    async def _generate(self, system: str, contents: list[dict], schema: dict | None = None,
                        max_tokens: int = 1024, temperature: float = STEADY_TEMPERATURE) -> str:
        config: dict = {"maxOutputTokens": max_tokens}
        if self.temperature_ok:
            config["temperature"] = temperature
        if schema:
            config["responseMimeType"] = "application/json"
            config["responseSchema"] = schema
        body = {"systemInstruction": {"parts": [{"text": system}]}, "contents": contents, "generationConfig": config}
        headers = {"x-goog-api-key": self.key, "content-type": "application/json", "user-agent": USER_AGENT}
        url = ENDPOINT.format(model=self.model)
        server_retries = SERVER_RETRIES
        while True:
            try:
                status, raw = await self._post(url, body, headers)
            except asyncio.TimeoutError as error:
                raise GeminiError("timeout") from error
            except aiohttp.ClientError as error:
                raise GeminiError("failed", str(error)) from error
            if status >= 500 and server_retries > 0:
                server_retries -= 1
                await asyncio.sleep(1.5)
                continue
            if status == 400 and "temperature" in config and "temperature" in raw.lower():
                log.warning("模型 %s 不吃 temperature，之後都不送", self.model)
                self.temperature_ok = False
                del config["temperature"]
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
        contents = chat_turns(history, text)
        return (await self._generate(CHAT_SYSTEM, contents, max_tokens=200, temperature=CHAT_TEMPERATURE)).strip()
