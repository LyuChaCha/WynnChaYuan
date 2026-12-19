from __future__ import annotations

import asyncio
import logging
import random
import re
import time
from collections import deque
from difflib import SequenceMatcher
from dataclasses import dataclass, field
from typing import Awaitable, Callable, Protocol

from .chat import Wake, guess_intent, skip_reason, speaks_english, used_term
from .gemini import SELF_NAME, GeminiError
from .lore import Lore, Term
from .names import Hit, NameBook, describe, explain, heading, lookup, split_hints

log = logging.getLogger("pocha")

EMBED_COLOUR = 0x7FD08A
HISTORY_SIZE = 15
RECENT_REPLIES = 10
SIMILAR = 0.6
REACTION_CHANCE = 0.08
REACTIONS = ("😏", "🙄", "🫠", "😎", "🍵", "👀")
DODGES = {
    "zh": ("這題我先裝沒看到", "我拒絕，理由是我懶", "這我不予置評", "你這樣問我很難做茶", "下一題",
           "我剛剛去泡水了，沒聽到", "這個我要先問我律師", "我選擇保持沉默，然後繼續躺"),
    "en": ("I'm pretending I didn't see that", "No. Reason: lazy", "No comment", "Next question",
           "I was steeping, didn't hear you", "Ask my lawyer", "I choose silence. And napping.", "Pass"),
}
CRASHES = {
    "zh": ("現在腦袋當機，等一下", "茶葉泡太久，腦袋糊掉了，晚點再叫我", "我卡住了，給我一點時間重開機"),
    "en": ("Brain's frozen, give me a minute", "Over-steeped. Try again later", "Stuck. Rebooting, hold on"),
}
REACT_BAIT = re.compile(r"可愛|好棒|好強|厲害|讚|喜歡你|愛你|好廢|廢物|好爛|笨|蠢|很吵|閉嘴|cute|love you|useless|dumb", re.I)
QUOTA_PAUSE_SECONDS = 120
MEANINGS = 4
LANG_NAMES = {"zh": "中文", "en": "English", "ja": "日本語", "ko": "한국어", "ru": "Русский", "th": "ไทย"}

TEXT = {
    "zh": {
        "start": "好，這個頻道我開始翻了：中文翻英文、英文翻繁中，其他語言兩種都給。叫我「破茶滾蛋」就停；{idle} 分鐘沒人講話我也會自己停。",
        "already": "我已經在翻這個頻道了啦。",
        "bye": "好啦好啦，我閃。要翻譯再叫我。",
        "not_on": "我本來就沒在翻啊，你叫我滾去哪。",
        "idle": "{idle} 分鐘沒新訊息，我先不翻了。要翻譯再叫我。",
        "quota": "現在翻不了，等一下再叫我。",
        "names_head": "遊戲名稱",
        "terms_head": "英文 ↔ 譯名",
        "sources_head": "資料來源",
        "from_corpus": "語料裡的寫法與說明如下。",
        "no_desc": "（語料沒有說明，只有譯名）",
        "more_head": "其他同名或相近的",
        "not_found": "語料跟劇情資料裡都查不到「{term}」，我不亂猜。",
        "unsure": "劇情資料裡沒寫到，我不確定，不亂講。",
        "footer": "破茶翻譯 · {lang} → {target}",
        "ask_footer": "照 WynnChaYuan 語料與劇情摘要回答",
    },
    "en": {
        "start": "Okay, translating this channel now: Chinese → English, English → Traditional Chinese, other languages → both. Say \"破茶 leave\" to stop; I also stop after {idle} quiet minutes.",
        "already": "I'm already translating this channel.",
        "bye": "Alright, I'm out. Call me when you need a translation.",
        "not_on": "I wasn't translating anything, but sure.",
        "idle": "No new messages for {idle} minutes, so I stopped translating. Call me again when needed.",
        "quota": "I can't translate right now, try again in a bit.",
        "names_head": "Game names",
        "terms_head": "English ↔ Chinese",
        "sources_head": "Sources",
        "from_corpus": "Here is what the corpus has.",
        "no_desc": "(no description in the corpus, name only)",
        "more_head": "Other matches",
        "not_found": "\"{term}\" isn't in the corpus or the lore notes, and I won't guess.",
        "unsure": "The lore notes don't cover that, so I'm not sure.",
        "footer": "Pocha · {lang} → {target}",
        "ask_footer": "Answered from the WynnChaYuan corpus and lore notes",
    },
}


@dataclass
class Message:
    id: int
    channel_id: int
    guild_id: int | None
    author_id: int
    author_name: str
    is_bot: bool
    content: str
    mentions_me: bool = False
    reply_to: "Message | None" = None


@dataclass
class Reply:
    to: int
    text: str | None = None
    embed: dict | None = None
    reaction: str | None = None


class Brain(Protocol):
    async def intent(self, text: str) -> tuple[str, str]: ...

    async def translate(self, text: str, glossary: list[tuple[str, str]], insist: list[str] | None = None) -> dict: ...

    async def answer(self, question: str, passages: list[str], facts: list[str]) -> str: ...

    async def chat(self, history: list[tuple[str, str]], text: str, facts: list[str],
                   avoid: list[str] | None = None, fresh: bool = False) -> str: ...


@dataclass
class Session:
    ui: str
    last: float
    paused_until: float = 0.0
    lock: asyncio.Lock = field(default_factory=asyncio.Lock)


Earlier = Callable[[], Awaitable[list[Message]]]


class Pocha:
    def __init__(self, brain: Brain, names: Callable[[], NameBook], lore: Callable[[], Lore], wake: Wake,
                 allowed_guilds: frozenset[int], idle_seconds: int = 1800, clock: Callable[[], float] = time.monotonic,
                 rng: random.Random | None = None):
        self.brain = brain
        self.names = names
        self.lore = lore
        self.wake = wake
        self.allowed = allowed_guilds
        self.idle_seconds = idle_seconds
        self.clock = clock
        self.sessions: dict[int, Session] = {}
        self.history: dict[int, deque] = {}
        self.quota_until = 0.0
        self.rng = rng or random.Random()
        self.recent: deque[str] = deque(maxlen=RECENT_REPLIES)
        self.last_excuse = ""

    def allowed_here(self, msg: Message) -> bool:
        return msg.guild_id is not None and msg.guild_id in self.allowed

    async def handle(self, msg: Message, earlier: Earlier) -> list[Reply]:
        if msg.is_bot or not self.allowed_here(msg):
            return []
        record = self.history.setdefault(msg.channel_id, deque(maxlen=HISTORY_SIZE))
        before = list(record)
        record.append((msg.author_name, msg.content))
        if self.wake.called(msg.content, msg.mentions_me):
            return await self._woken(msg, earlier, before)
        session = self.sessions.get(msg.channel_id)
        if session:
            session.last = self.clock()
            return await self._translate(msg, session)
        return []

    def sweep(self) -> list[tuple[int, str]]:
        now = self.clock()
        gone = []
        for channel, session in list(self.sessions.items()):
            if now - session.last > self.idle_seconds:
                del self.sessions[channel]
                gone.append((channel, self._say(session.ui, "idle")))
        return gone

    def _say(self, ui: str, key: str, **values) -> str:
        return TEXT[ui][key].format(idle=self.idle_seconds // 60, **values)

    def _pause(self, error: GeminiError) -> float:
        return self.clock() + max(error.retry_after or QUOTA_PAUSE_SECONDS, 10)

    async def _woken(self, msg: Message, earlier: Earlier, before: list[tuple[str, str]]) -> list[Reply]:
        said = self.wake.strip(msg.content)
        ui = "en" if speaks_english(said) else "zh"
        try:
            intent, term = await self.brain.intent(said or msg.content)
        except GeminiError as error:
            log.warning("判斷意圖失敗，改用關鍵字：%s", error.describe())
            intent, term = guess_intent(said)
        if intent == "leave":
            was = self.sessions.pop(msg.channel_id, None)
            return [Reply(msg.id, text=self._say(ui, "bye" if was else "not_on"))]
        if intent == "translate":
            return await self._start(msg, ui, earlier)
        if intent == "ask":
            return [await self._ask(msg, ui, said, term.strip() or said)]
        return [await self._chat(msg, ui, said, before)]

    async def _start(self, msg: Message, ui: str, earlier: Earlier) -> list[Reply]:
        session = self.sessions.get(msg.channel_id)
        if session:
            session.last = self.clock()
            replies = [Reply(msg.id, text=self._say(ui, "already"))]
        else:
            session = Session(ui=ui, last=self.clock())
            self.sessions[msg.channel_id] = session
            replies = [Reply(msg.id, text=self._say(ui, "start"))]
        target = msg.reply_to
        if target is None:
            for older in await earlier():
                if not older.is_bot and older.author_id != msg.author_id and not self.wake.called(older.content, older.mentions_me):
                    target = older
                    break
        if target is not None and not target.is_bot:
            replies.extend(await self._translate(target, session, force=True))
        return replies

    def _gather(self, question: str, term: str) -> tuple[list[Hit], list[Term]]:
        book, lore = self.names(), self.lore()
        bare, hinted = split_hints(term)
        hinted |= split_hints(question)[1]
        hits = lookup(book, term, hinted=hinted) or book.find(question)
        terms = [t for t in lore.find_terms(bare or term) if not any(t.en.lower() == h.en.lower() for h in hits)]
        return hits, terms

    async def _ask(self, msg: Message, ui: str, question: str, term: str) -> Reply:
        hits, terms = self._gather(question, term)
        names = [term] + [n for h in hits for n in (h.en, h.zh_tw or h.local)] + [t.en for t in terms]
        passages = self.lore().search(question, names)
        if not hits and not terms and not passages:
            return Reply(msg.id, text=self._say(ui, "not_found", term=term))
        facts = [self._fact(h) for h in hits] + [f"{t.en} = {t.zh}" + (f"（{t.note}）" if t.note else "") for t in terms]
        body = ""
        if (passages or any(h.desc for h in hits)) and self.clock() >= self.quota_until:
            try:
                body = await self.brain.answer(question, [f"［{p.trail}］\n{p.text}" for p in passages], facts)
            except GeminiError as error:
                log.warning("查資料回答失敗：%s", error.describe())
                if error.kind == "quota":
                    self.quota_until = self._pause(error)
        if not body:
            body = self._say(ui, "from_corpus") if hits or terms else self._say(ui, "unsure")
        featured = [h for h in hits if h.desc][:MEANINGS] or hits[:1]
        fields = [{"name": heading(h, ui)[:250], "value": explain(h, ui) or self._say(ui, "no_desc")} for h in featured]
        extra = [describe(h, ui) for h in hits if h not in featured] + [f"**{t.en}** ↔ {t.zh}" for t in terms[:6]]
        if extra:
            fields.append({"name": self._say(ui, "more_head"), "value": "\n".join(extra)[:1000]})
        if passages:
            links = [f"[{p.trail or p.file}](<{p.link()}>)" for p in passages]
            fields.append({"name": self._say(ui, "sources_head"), "value": "\n".join(dict.fromkeys(links))[:1000]})
        embed = {"title": term[:250], "description": body[:3900], "color": EMBED_COLOUR,
                 "footer": {"text": self._say(ui, "ask_footer")}, "fields": fields}
        return Reply(msg.id, embed=embed)

    @staticmethod
    def _fact(hit: Hit) -> str:
        line = f"{hit.zh_tw or hit.local} = {hit.en}（{'、'.join(hit.cats)}）"
        if hit.desc:
            english, local = hit.desc
            line += f"\n  英文說明：{english}" + (f"\n  譯文說明：{local}" if local else "")
        return line

    def _excuse(self, ui: str, pool: dict[str, tuple[str, ...]]) -> str:
        choices = [line for line in pool[ui] if line != self.last_excuse] or list(pool[ui])
        self.last_excuse = self.rng.choice(choices)
        return self.last_excuse

    def _echo(self, reply: str) -> float:
        return max((SequenceMatcher(None, reply, old).ratio() for old in self.recent), default=0.0)

    async def _chat(self, msg: Message, ui: str, said: str, history: list[tuple[str, str]]) -> Reply:
        if REACT_BAIT.search(said) and self.rng.random() < REACTION_CHANCE:
            return Reply(msg.id, reaction=self.rng.choice(REACTIONS))
        hits = self.names().find(said)
        facts = [f"{hit.zh_tw or hit.local} = {hit.en}" for hit in hits]
        if self.clock() < self.quota_until:
            return Reply(msg.id, text=self._excuse(ui, CRASHES))
        text = f"{msg.author_name}：{msg.content}"
        avoid = list(self.recent)
        try:
            reply = await self.brain.chat(history, text, facts, avoid)
            if reply and self._echo(reply) >= SIMILAR:
                try:
                    again = await self.brain.chat(history, text, facts, avoid, fresh=True)
                    if again and self._echo(again) < self._echo(reply):
                        reply = again
                except GeminiError as error:
                    log.warning("重抽失敗，用第一次的：%s", error.describe())
        except GeminiError as error:
            log.warning("閒聊失敗：%s", error.describe())
            if error.kind == "quota":
                self.quota_until = self._pause(error)
            dodge = error.kind in ("blocked", "empty")
            return Reply(msg.id, text=self._excuse(ui, DODGES if dodge else CRASHES))
        reply = reply[:1800]
        if not reply:
            return Reply(msg.id, text=self._excuse(ui, DODGES))
        self.history[msg.channel_id].append((SELF_NAME, reply))
        self.recent.append(reply)
        return Reply(msg.id, text=reply)

    async def _translate(self, msg: Message, session: Session, force: bool = False) -> list[Reply]:
        hits = self.names().find(msg.content)
        reason = skip_reason(msg.content, hits)
        if reason and not (force and reason in ("short", "bilingual")):
            return []
        if self.clock() < session.paused_until:
            return []
        async with session.lock:
            try:
                result = await self._gemini_translate(msg.content, hits)
            except GeminiError as error:
                log.warning("翻譯失敗：%s", error.describe())
                if error.kind != "quota":
                    return []
                session.paused_until = self._pause(error)
                return [Reply(msg.id, text=self._say(session.ui, "quota"))]
        embed = self._embed(result, hits, session.ui)
        return [Reply(msg.id, embed=embed)] if embed else []

    async def _gemini_translate(self, text: str, hits: list[Hit]) -> dict:
        glossary = [(h.en, h.zh_tw or h.local) if h.side == "en" else (h.local, h.en) for h in hits]
        result = await self.brain.translate(text, glossary)
        missing = self._missing(result, hits)
        if missing:
            retry = await self.brain.translate(text, glossary, insist=missing)
            if len(self._missing(retry, hits)) < len(missing):
                result = retry
        return result

    @staticmethod
    def _missing(result: dict, hits: list[Hit]) -> list[str]:
        missing = []
        for hit in hits:
            if result.get("en") and hit.side != "en" and not used_term(result["en"], hit.en):
                missing.append(f"{hit.local} → {hit.en}")
            if result.get("zh_tw") and hit.side == "en" and not used_term(result["zh_tw"], hit.zh_tw or hit.local):
                missing.append(f"{hit.en} → {hit.zh_tw or hit.local}")
        return missing

    def _embed(self, result: dict, hits: list[Hit], ui: str) -> dict | None:
        lang = (result.get("lang") or "").lower()[:2]
        zh, en = result.get("zh_tw", "").strip(), result.get("en", "").strip()
        if lang == "zh":
            parts, target = [en], "English"
        elif lang == "en":
            parts, target = [zh], "繁體中文"
        else:
            parts, target = [f"**繁體中文**\n{zh}" if zh else "", f"**English**\n{en}" if en else ""], "繁體中文 + English"
        description = "\n\n".join(p for p in parts if p)
        if not description:
            return None
        embed = {"color": EMBED_COLOUR, "description": description[:3900],
                 "footer": {"text": self._say(ui, "footer", lang=LANG_NAMES.get(lang, lang or "?"), target=target)}}
        if hits:
            embed["fields"] = [{"name": self._say(ui, "names_head"),
                                "value": "\n".join(describe(hit, ui) for hit in hits[:10])[:1000]}]
        return embed
