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

LOOKUP_ORDER = ("quest", "mini", "raid", "dungeon", "lootrun", "discovery", "cave", "event", "altar", "trial",
                "npc", "ability", "item", "mob", "gear")
MAIN_LANG = "zh_tw"
EXTRA_LANGS = ("zh_cn", "ja_jp", "ko_kr", "ru_ru", "th_th")
LANGS = (MAIN_LANG, *EXTRA_LANGS)

CAT_LABELS = {
    "zh": {"quest": "任務", "mini": "迷你任務", "raid": "討伐戰", "dungeon": "地城", "lootrun": "掠奪長征營地",
           "discovery": "探索點", "cave": "洞窟", "event": "世界事件", "altar": "首領祭壇", "trial": "計時賽",
           "npc": "NPC", "mob": "怪物", "ability": "技能", "item": "素材", "gear": "裝備"},
    "en": {"quest": "Quest", "mini": "Mini-Quest", "raid": "Raid", "dungeon": "Dungeon", "lootrun": "Lootrun Camp",
           "discovery": "Discovery", "cave": "Cave", "event": "World Event", "altar": "Boss Altar", "trial": "Time Trial",
           "npc": "NPC", "mob": "Mob", "ability": "Ability", "item": "Ingredient", "gear": "Gear"},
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
            _, en, dst, flags = row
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
        main = self.tables.get(MAIN_LANG)
        if main:
            for _, en, dst, _ in main.rows:
                self.zh_tw_of.setdefault(en, dst)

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
                mask, en, dst, _ = table.rows[index]
                key = (en, dst if lang == MAIN_LANG else self.zh_tw_of.get(en, dst))
                if key in seen:
                    continue
                seen.add(key)
                cats = tuple(c for i, c in enumerate(table.cats) if mask >> i & 1)
                found.append(Hit(en=en, local=dst, zh_tw=self.zh_tw_of.get(en) if lang != MAIN_LANG else dst,
                                 cats=cats, side=side, lang=lang))
        return found


def _hit(table: NameTable, row: list, side: str, zh_tw_of: dict) -> Hit:
    mask, en, dst, _ = row
    cats = tuple(c for i, c in enumerate(table.cats) if mask >> i & 1)
    zh_tw = dst if table.lang == MAIN_LANG else zh_tw_of.get(en)
    return Hit(en=en, local=dst, zh_tw=zh_tw, cats=cats, side=side, lang=table.lang)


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


def lookup(book: "NameBook", term: str, limit: int = 8) -> list[Hit]:
    words, dense = word_key(term), squeeze(fold(term))[0]
    if not dense:
        return []
    exact, partial, seen = [], [], set()
    langs = langs_for(term)
    for table in book.tables.values():
        if table.lang not in langs:
            continue
        main = table.lang == MAIN_LANG
        for row, (en_key, dst_key) in zip(table.rows, table.keys):
            if main and words and en_key in (words, words + "s") or (main and words and en_key + "s" == words):
                bucket, side = exact, "en"
            elif dst_key == dense:
                bucket, side = exact, "local"
            elif main and words and len(words) >= 4 and (" " + words + " ") in (" " + en_key + " "):
                bucket, side = partial, "en"
            elif is_dense(term) and len(dense) >= 2 and dense in dst_key:
                bucket, side = partial, "local"
            else:
                continue
            hit = _hit(table, row, side, book.zh_tw_of)
            key = (hit.en, hit.zh_tw or hit.local)
            if key not in seen:
                seen.add(key)
                bucket.append(hit)
    partial.sort(key=lambda h: (min((LOOKUP_ORDER.index(c) for c in h.cats if c in LOOKUP_ORDER), default=99), len(h.en)))
    return (exact + partial)[:limit]


def describe(hit: Hit, ui: str = "zh") -> str:
    labels = CAT_LABELS[ui]
    english = f"[{hit.en}](<{hit.wiki()}>)" if hit.wiki() else hit.en
    local = hit.zh_tw or hit.local
    if hit.lang != MAIN_LANG and hit.zh_tw and hit.local != hit.zh_tw:
        local = f"{hit.local}／{hit.zh_tw}"
    kinds = "、".join(labels.get(c, c) for c in hit.cats) if ui == "zh" else ", ".join(labels.get(c, c) for c in hit.cats)
    kinds = f"（{kinds}）" if ui == "zh" else f" ({kinds})"
    return f"**{local}** ↔ {english}{kinds}" if hit.side == "local" else f"**{english}** ↔ {local}{kinds}"


def load_book(folder: Path) -> NameBook:
    tables = {}
    for lang in LANGS:
        path = folder / f"names-{lang}.json"
        if path.exists():
            tables[lang] = json.loads(path.read_text(encoding="utf-8"))
    return NameBook(tables)
