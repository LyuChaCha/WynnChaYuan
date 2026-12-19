from __future__ import annotations

import json
import re
import unicodedata
from dataclasses import dataclass, field
from pathlib import Path
from urllib.parse import quote

DENSE_RANGES = "\u0e00-\u0e7f\u1100-\u11ff\u3040-\u30ff\u3400-\u4dbf\u4e00-\u9fff\uac00-\ud7af\uf900-\ufaff\uff66-\uff9f"
DENSE = re.compile(f"[{DENSE_RANGES}]")
QUOTES = re.compile("['’‘`´]")
WORD = re.compile(r"[^\W_]+")

LOOKUP_ORDER = ("majorid", "ability", "aspect", "identification", "archetype", "term", "item", "gear",
                "quest", "mini", "raid", "dungeon", "lootrun", "discovery", "cave", "event", "altar", "trial",
                "npc", "mob")
HINTS = {
    "majorid": r"major\s*ids?|主要詞條|大詞條|詞條|词条",
    "ability": r"技能樹|技能|abilit(?:y|ies)|skills?",
    "aspect": r"意象|aspects?",
    "identification": r"屬性|属性|identifications?|stats?",
    "archetype": r"流派|archetypes?",
    "item": r"素材|材料|ingredients?",
    "gear": r"裝備|武器|防具|gear|weapons?",
    "quest": r"任務|quests?",
    "mob": r"怪物|mobs?|monsters?",
    "npc": r"\bnpc\b|人物|角色",
}
MAIN_LANG = "zh_tw"
EXTRA_LANGS = ("zh_cn", "ja_jp", "ko_kr", "ru_ru", "th_th")
LANGS = (MAIN_LANG, *EXTRA_LANGS)

CAT_LABELS = {
    "zh": {"quest": "任務", "mini": "迷你任務", "raid": "討伐戰", "dungeon": "地城", "lootrun": "掠奪長征營地",
           "discovery": "探索點", "cave": "洞窟", "event": "世界事件", "altar": "首領祭壇", "trial": "計時賽",
           "npc": "NPC", "mob": "怪物", "ability": "技能", "item": "素材", "gear": "裝備",
           "majorid": "Major ID", "aspect": "意象", "identification": "屬性詞條", "archetype": "流派", "term": "技能術語"},
    "en": {"quest": "Quest", "mini": "Mini-Quest", "raid": "Raid", "dungeon": "Dungeon", "lootrun": "Lootrun Camp",
           "discovery": "Discovery", "cave": "Cave", "event": "World Event", "altar": "Boss Altar", "trial": "Time Trial",
           "npc": "NPC", "mob": "Mob", "ability": "Ability", "item": "Ingredient", "gear": "Gear",
           "majorid": "Major ID", "aspect": "Aspect", "identification": "Identification", "archetype": "Archetype",
           "term": "Ability term"},
}


def fold(text: str) -> str:
    return QUOTES.sub("", unicodedata.normalize("NFKC", text)).lower()


def words_of(folded: str) -> list[tuple[str, int, int]]:
    blanked = DENSE.sub(" ", folded)
    return [(m.group(0), m.start(), m.end()) for m in WORD.finditer(blanked)]


def word_key(text: str) -> str:
    return " ".join(w for w, _, _ in words_of(fold(text)))


def squeeze(folded: str) -> tuple[str, list[int], list[bool]]:
    kept, at, gap = [], [], []
    spaced = True
    for i, ch in enumerate(folded):
        if ch.isspace():
            spaced = True
            continue
        kept.append(ch)
        at.append(i)
        gap.append(spaced)
        spaced = False
    gap.append(True)
    return "".join(kept), at, gap


def is_dense(text: str) -> bool:
    return bool(DENSE.search(text))


def latin_word_char(ch: str) -> bool:
    return (ch.isalnum()) and not DENSE.match(ch)


@dataclass(frozen=True)
class Hit:
    en: str
    local: str
    zh_tw: str | None
    cats: tuple[str, ...]
    side: str
    lang: str
    desc: tuple[str, str] | None = None

    def wiki(self) -> str | None:
        if "quest" not in self.cats:
            return None
        return "https://wynncraft.wiki.gg/wiki/" + quote(self.en.replace(" ", "_"), safe="_()")


@dataclass
class NameTable:
    lang: str
    rows: list
    cats: list
    words: dict = field(default_factory=dict)
    dense: dict = field(default_factory=dict)
    longest_words: int = 1
    longest_dense: int = 0
    shortest_dense: int = 1 << 30
    keys: list = field(default_factory=list)

    @classmethod
    def build(cls, lang: str, data: dict, english_side: bool) -> "NameTable":
        table = cls(lang=lang, rows=list(data.get("rows") or []), cats=list(data.get("cats") or []))
        for index, row in enumerate(table.rows):
            _, en, dst, flags = row[:4]
            table.keys.append((word_key(en), squeeze(fold(dst))[0]))
            if english_side and flags & 1:
                table._put_words(word_key(en), (index, "en"))
            if flags & 2:
                if is_dense(dst):
                    key = squeeze(fold(dst))[0]
                    table.longest_dense = max(table.longest_dense, len(key))
                    table.shortest_dense = min(table.shortest_dense, len(key))
                    table.dense.setdefault(key, []).append((index, "local"))
                else:
                    table._put_words(word_key(dst), (index, "local"))
        return table

    def _put_words(self, key: str, hit: tuple[int, str]) -> None:
        if not key:
            return
        self.longest_words = max(self.longest_words, len(key.split()))
        self.words.setdefault(key, []).append(hit)

    def spans(self, folded: str) -> list[tuple[int, int, str, list]]:
        found = []
        tokens = words_of(folded)
        for i in range(len(tokens)):
            key = ""
            for n in range(1, min(self.longest_words, len(tokens) - i) + 1):
                word, _, end = tokens[i + n - 1]
                key = word if n == 1 else key + " " + word
                hits = self.words.get(key)
                if not hits and len(word) > 3 and word.endswith("s"):
                    hits = self.words.get(key[:-1])
                if hits:
                    found.append((tokens[i][1], end, self.lang, hits))
        if self.dense:
            text, at, gap = squeeze(folded)

            def glued(i: int) -> bool:
                return 0 < i < len(text) and not gap[i] and latin_word_char(text[i - 1]) and latin_word_char(text[i])

            for i in range(len(text)):
                top = min(self.longest_dense, len(text) - i)
                for n in range(top, self.shortest_dense - 1, -1):
                    hits = self.dense.get(text[i:i + n])
                    if hits and not glued(i) and not glued(i + n):
                        found.append((at[i], at[i + n - 1] + 1, self.lang, hits))
        return found


class NameBook:
    def __init__(self, tables: dict[str, dict]):
        self.tables = {}
        for lang in LANGS:
            if lang in tables:
                self.tables[lang] = NameTable.build(lang, tables[lang], english_side=lang == MAIN_LANG)
        self.zh_tw_of: dict[str, str] = {}
        self.desc_of: dict[str, tuple[str, str]] = {}
        main = self.tables.get(MAIN_LANG)
        if main:
            for row in main.rows:
                self.zh_tw_of.setdefault(row[1], row[2])
                if len(row) > 4 and row[4]:
                    self.desc_of.setdefault(row[1], tuple(row[4]))

    def __bool__(self) -> bool:
        return bool(self.tables)

    def find(self, message: str) -> list[Hit]:
        folded = fold(message or "")
        spans = [span for table in self.tables.values() for span in table.spans(folded)]
        spans.sort(key=lambda s: (-(s[1] - s[0]), s[0], LANGS.index(s[2])))
        taken = [False] * (len(folded) + 1)
        kept = []
        for start, end, lang, hits in spans:
            if any(taken[start:end]):
                continue
            for i in range(start, end):
                taken[i] = True
            kept.append((start, lang, hits))
        kept.sort(key=lambda k: k[0])
        found: list[Hit] = []
        seen = set()
        for _, lang, hits in kept:
            table = self.tables[lang]
            for index, side in hits:
                hit = self.hit(table, table.rows[index], side)
                key = (hit.en, hit.zh_tw or hit.local)
                if key in seen:
                    continue
                seen.add(key)
                found.append(hit)
        return found

    def hit(self, table: NameTable, row: list, side: str) -> Hit:
        mask, en, dst = row[:3]
        cats = tuple(sorted((c for i, c in enumerate(table.cats) if mask >> i & 1),
                            key=lambda c: LOOKUP_ORDER.index(c) if c in LOOKUP_ORDER else len(LOOKUP_ORDER)))
        zh_tw = dst if table.lang == MAIN_LANG else self.zh_tw_of.get(en)
        own = tuple(row[4]) if len(row) > 4 and row[4] else None
        desc = self.desc_of.get(en) if table.lang in (MAIN_LANG, "zh_cn") or own is None else own
        return Hit(en=en, local=dst, zh_tw=zh_tw, cats=cats, side=side, lang=table.lang, desc=desc or own)


def split_hints(term: str) -> tuple[str, set[str]]:
    wanted = set()
    for cat, pattern in HINTS.items():
        found = re.compile(pattern, re.I)
        if found.search(term):
            wanted.add(cat)
            term = found.sub(" ", term)
    if "majorid" in wanted:
        wanted.add("identification")
    return re.sub(r"\s+", " ", term).strip(" 的之?？"), wanted


def rank(hit: Hit) -> int:
    return min((LOOKUP_ORDER.index(c) for c in hit.cats if c in LOOKUP_ORDER), default=len(LOOKUP_ORDER))


def langs_for(term: str) -> tuple[str, ...]:
    if re.search("[\u3040-\u30ff]", term):
        return ("ja_jp",)
    if re.search("[\uac00-\ud7af]", term):
        return ("ko_kr",)
    if re.search("[\u0e00-\u0e7f]", term):
        return ("th_th",)
    if re.search("[\u0400-\u04ff]", term):
        return ("ru_ru",)
    return (MAIN_LANG, "zh_cn")


def lookup(book: "NameBook", term: str, limit: int = 8, hinted: set[str] | None = None) -> list[Hit]:
    bare, wanted = split_hints(term)
    wanted |= hinted or set()
    words, dense = word_key(bare), squeeze(fold(bare))[0]
    if not dense:
        return []
    found: list[tuple[int, Hit]] = []
    seen = set()
    langs = langs_for(bare)
    for table in book.tables.values():
        if table.lang not in langs:
            continue
        main = table.lang == MAIN_LANG
        for row, (en_key, dst_key) in zip(table.rows, table.keys):
            if main and words and (en_key in (words, words + "s") or en_key + "s" == words):
                exact, side = True, "en"
            elif dst_key == dense:
                exact, side = True, "local"
            elif main and words and len(words) >= 4 and (" " + words + " ") in (" " + en_key + " "):
                exact, side = False, "en"
            elif is_dense(bare) and len(dense) >= 2 and dense in dst_key:
                exact, side = False, "local"
            else:
                continue
            hit = book.hit(table, row, side)
            key = (hit.en, hit.zh_tw or hit.local)
            if key not in seen:
                seen.add(key)
                found.append((0 if exact else 1, hit))
    found.sort(key=lambda item: (not (wanted & set(item[1].cats)), item[0], rank(item[1]), len(item[1].en)))
    return [hit for _, hit in found[:limit]]


def describe(hit: Hit, ui: str = "zh") -> str:
    labels = CAT_LABELS[ui]
    english = f"[{hit.en}](<{hit.wiki()}>)" if hit.wiki() else hit.en
    local = hit.zh_tw or hit.local
    if hit.lang != MAIN_LANG and hit.zh_tw and hit.local != hit.zh_tw:
        local = f"{hit.local}／{hit.zh_tw}"
    kinds = "、".join(labels.get(c, c) for c in hit.cats) if ui == "zh" else ", ".join(labels.get(c, c) for c in hit.cats)
    kinds = f"（{kinds}）" if ui == "zh" else f" ({kinds})"
    return f"**{local}** ↔ {english}{kinds}" if hit.side == "local" else f"**{english}** ↔ {local}{kinds}"


def kinds(hit: Hit, ui: str = "zh") -> str:
    labels = CAT_LABELS[ui]
    return ("、" if ui == "zh" else ", ").join(labels.get(c, c) for c in hit.cats)


def heading(hit: Hit, ui: str = "zh") -> str:
    local = hit.zh_tw or hit.local
    if ui == "zh":
        return f"{local} ↔ {hit.en}（{kinds(hit, ui)}）"
    return f"{hit.en} ↔ {local} ({kinds(hit, ui)})"


def explain(hit: Hit, ui: str = "zh", limit: int = 400) -> str:
    text = ""
    if hit.desc:
        english, local = hit.desc
        text = (english if ui == "en" else local) or english or local
    if hit.wiki():
        text = (text + "\n" if text else "") + f"[wiki](<{hit.wiki()}>)"
    return text[:limit]


def load_book(folder: Path) -> NameBook:
    tables = {}
    for lang in LANGS:
        path = folder / f"names-{lang}.json"
        if path.exists():
            tables[lang] = json.loads(path.read_text(encoding="utf-8"))
    return NameBook(tables)
