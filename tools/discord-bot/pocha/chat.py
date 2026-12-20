from __future__ import annotations

import re

from .names import Hit, fold, squeeze

URL = re.compile(r"https?://\S+|www\.\S+", re.I)
DISCORD_TOKEN = re.compile(r"<a?:\w+:\d+>|<[@#][!&]?\d+>|<t:\d+(?::\w)?>")
HAN = re.compile(r"[\u3400-\u4dbf\u4e00-\u9fff\uf900-\ufaff]")
KANA = re.compile(r"[\u3040-\u30ff]")
HANGUL = re.compile(r"[\uac00-\ud7af\u1100-\u11ff]")
CYRILLIC = re.compile(r"[\u0400-\u04ff]")
THAI = re.compile(r"[\u0e00-\u0e7f]")
LATIN_WORD = re.compile(r"[A-Za-zÀ-ÿ]{2,}")
LAUGH = re.compile(r"^(?:[哈呵嘻嘿草笑欸喔哦嗯啊耶嗚喵好讚]|xd|lol|lmao|ok|okay|kk|gg|ty|thx|w)+$", re.I)
SEPARATOR = r"[\s,，、.。!！?？~～:：;；…]"

LEAVE_HINTS = re.compile(r"滾|離開|离开|退下|閉嘴|闭嘴|不用翻|別翻|别翻|\bleave\b|\bstop\b|go away|shut up", re.I)
TRANSLATE_HINTS = re.compile(r"翻譯|翻译|翻一下|幫忙翻|帮忙翻|\btranslat", re.I)
ASK_HINTS = re.compile(r"是什麼|是什么|是誰|是谁|叫什麼|叫什么|英文|中文|譯名|译名|哪個|哪个|詞條|词条|"
                       r"what is|what's|who is|who's|called|major\s*ids?", re.I)


class Wake:
    def __init__(self, names: list[str], casual: list[str]):
        self.anywhere = [n for n in names if n and n not in casual]
        self.casual = [n for n in casual if n and n in names]
        self.pattern = re.compile("|".join(self._piece(n) for n in self.anywhere), re.I) if self.anywhere else None
        casual_alt = "|".join(re.escape(n) for n in self.casual)
        self.casual_pattern = re.compile(
            rf"^(?:{SEPARATOR}|嘿|欸|喂)*(?:{casual_alt})(?:{SEPARATOR}|$)|(?:^|{SEPARATOR})(?:{casual_alt}){SEPARATOR}*$",
            re.I) if self.casual else None
        self.strip_pattern = re.compile("|".join(self._piece(n) for n in self.anywhere + self.casual), re.I)

    @staticmethod
    def _piece(name: str) -> str:
        return rf"(?<![A-Za-z0-9]){re.escape(name)}(?![A-Za-z0-9])" if re.search(r"[A-Za-z]", name) else re.escape(name)

    def called(self, content: str, mentions_me: bool) -> bool:
        text = DISCORD_TOKEN.sub(" ", content or "").strip()
        if mentions_me:
            return True
        if self.pattern and self.pattern.search(text):
            return True
        return bool(self.casual_pattern and self.casual_pattern.search(text))

    def strip(self, content: str) -> str:
        text = self.strip_pattern.sub(" ", DISCORD_TOKEN.sub(" ", content or ""))
        return re.sub(r"\s+", " ", text).strip(" ,，、:：")


def plain_text(content: str) -> str:
    text = DISCORD_TOKEN.sub(" ", URL.sub(" ", content or ""))
    return "".join(ch for ch in text if ch.isalnum() or ch.isspace()).strip()


def speaks_english(text: str) -> bool:
    text = plain_text(text)
    return not HAN.search(text) and not KANA.search(text) and len(LATIN_WORD.findall(text)) >= 1


def guess_intent(text: str) -> tuple[str, str]:
    if LEAVE_HINTS.search(text):
        return "leave", ""
    if TRANSLATE_HINTS.search(text):
        return "translate", ""
    if ASK_HINTS.search(text):
        term = re.sub(ASK_HINTS, " ", text)
        return "ask", re.sub(r"[\s?？。!！]+", " ", term).strip()
    return "chat", ""


def outside_names(text: str, hits: list[Hit]) -> str:
    folded = fold(text)
    for hit in hits:
        for name in (hit.en, hit.local, hit.zh_tw or ""):
            if name:
                folded = folded.replace(fold(name), " ")
    return folded


def skip_reason(content: str, hits: list[Hit]) -> str | None:
    text = plain_text(content)
    if not text:
        return "empty"
    if LAUGH.match(re.sub(r"\s+", "", text)):
        return "filler"
    rest = outside_names(text, hits)
    han = len(HAN.findall(rest))
    latin = LATIN_WORD.findall(rest)
    other = KANA.search(rest) or HANGUL.search(rest) or CYRILLIC.search(rest) or THAI.search(rest)
    if not hits and not other and han < 3 and len(latin) < 2:
        return "short"
    if han >= 4 and len(latin) >= 4:
        return "bilingual"
    return None


def used_term(translation: str, term: str) -> bool:
    if not term:
        return True
    return squeeze(fold(term))[0] in squeeze(fold(translation))[0]
