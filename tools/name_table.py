"""Discord 機器人認遊戲名稱用的名稱表：任務、地點、NPC、怪物、物品、技能這類完整名稱的英文與譯名。

build-translate-index.py 會順便跑這支，每個語言輸出一份 names-<語言>.json：
{"cats": [類別…], "rows": [[類別位元, 英文, 譯名, 比對旗標, [英文說明, 譯文說明]?], …]}
比對旗標 1＝英文那邊可以拿來比對，2＝譯名那邊可以；一般字（Light、殭屍）只留另一邊或整條不收，
遊戲機制（見 name_mechanics.py）兩邊都不能比對也照樣收，給機器人查「X 是什麼」用。
"""
from __future__ import annotations

import json
import re
import unicodedata
from collections import Counter, defaultdict
from pathlib import Path

from name_mechanics import Mechanics

CATS = ["quest", "mini", "raid", "dungeon", "lootrun", "discovery", "cave", "event", "altar", "trial",
        "npc", "mob", "ability", "item", "gear", "majorid", "aspect", "identification", "archetype", "term"]
LOOSE_CATS = {"npc", "mob", "ability", "item", "gear", "identification", "archetype", "term"}
MECHANIC_CATS = {"majorid", "aspect", "ability", "identification", "archetype", "term"}

CARD_LABELS = {
    "Quest": "quest", "Mini-Quest": "mini", "Cave": "cave", "Secret Discovery": "discovery",
    "World Discovery": "discovery", "Territorial Discovery": "discovery", "World Event": "event",
    "Dungeon": "dungeon", "Boss Altar": "altar", "Time Trial": "trial", "Raid": "raid", "Lootrun Camp": "lootrun",
}
CARD = re.compile(r"^([^\[\]{}\n]+?) \[(" + "|".join(re.escape(k) for k in CARD_LABELS) + r")\]$")
TAIL_LABEL = re.compile(r"^(.+?)\s*[\[［【][^\[\]［］【】]+[\]］】]$")
HEAD_LABEL = re.compile(r"^[\[［【][^\[\]［］【】]+[\]］】]\s*(.+)$")
MOB_SRC = re.compile(r"^(?:\{#\} )?([^{}\n]+?) \{#\}\{#\}$")
MOB_DST = re.compile(r"^(?:\{#\} ?)?([^{}\n]+?)\s*\{#\}\{#\}$")
MARKERS = re.compile(r"\{c\d*\}|\{/\}|\{c:[a-z_]+\}")
SENTENCE = re.compile(r"[!?:;<>\[\]\"“”…]|\.$|\.\s|^-|^Chapter [IVXL]+$")
LINKING = {"of", "the", "and", "a", "an", "in", "on", "at", "to", "for", "with", "from", "by", "de", "du", "la", "le", "von", "der"}
DENSE = re.compile("[\u0e00-\u0e7f\u1100-\u11ff\u3040-\u30ff\u3400-\u4dbf\u4e00-\u9fff\uac00-\ud7af\uf900-\ufaff\uff66-\uff9f]")
QUOTES = re.compile("['’‘`´]")
SKIP = {"quest-dialogue.json", "secret-dialogue.json"}
CAPITALISED_NOUNS = {"de_de"}


def clean(text: str) -> str:
    text = MARKERS.sub("", text or "")
    text = re.sub("À+", " ", text)
    return re.sub(r"\s+", " ", text).strip()


def fold(text: str) -> str:
    return QUOTES.sub("", unicodedata.normalize("NFKC", text)).lower()


def tokens(text: str, keep_case: bool = False) -> list[str]:
    text = DENSE.sub(" ", QUOTES.sub("", unicodedata.normalize("NFKC", text)))
    words = re.findall(r"[^\W_]+", text)
    return words if keep_case else [w.lower() for w in words]


def words_key(text: str) -> str:
    return " ".join(tokens(text))


def dense_key(text: str) -> str:
    return re.sub(r"\s+", "", fold(text))


def is_dense(text: str) -> bool:
    return bool(DENSE.search(text))


def load_pairs(base: Path) -> list[tuple[str, str, str, dict | None]]:
    pairs = []
    for path in sorted(base.rglob("*.json")):
        rel = path.relative_to(base).as_posix()
        if rel in SKIP or rel.startswith("_") or "/_" in rel:
            continue
        data = json.loads(path.read_text(encoding="utf-8-sig"))
        if isinstance(data.get("entries"), dict):
            for entry in data["entries"].values():
                if isinstance(entry, dict):
                    pairs.append((rel, entry.get("src", ""), entry.get("dst") or "", entry))
        else:
            for key, value in data.items():
                if isinstance(value, str) and not key.startswith("_"):
                    pairs.append((rel, key, value, None))
    return pairs


def plain_name(en: str) -> bool:
    if not en or len(en) > 60 or "{" in en or "\n" in en or "_" in en or SENTENCE.search(en):
        return False
    first = re.search(r"[A-Za-z]", en)
    return bool(first) and first.group(0).isupper()


def title_case(en: str) -> bool:
    words = re.findall(r"[^\W_]+", en)
    return all(w[0].isupper() or w[0].isdigit() or w in LINKING for w in words)


def npc_candidates(pairs) -> set[str]:
    return {" ".join(tokens(src, keep_case=True)) for rel, src, _, _ in pairs
            if rel == "npc.json" and "{" not in src and "\n" not in src}


def known_npcs(pairs, candidates: set[str]) -> set[str]:
    story = [(rel, src, entry) for rel, src, _, entry in pairs if rel.startswith(("quest/", "secret/"))]
    known = {" ".join(tokens(entry["speaker"], keep_case=True)) for _, _, entry in story if entry and entry.get("speaker")}
    longest = max((len(c.split()) for c in candidates), default=1)
    for _, src, _ in story:
        words = tokens(src, keep_case=True)
        for i in range(len(words)):
            for n in range(1, min(longest, len(words) - i) + 1):
                phrase = " ".join(words[i:i + n])
                if phrase in candidates:
                    known.add(phrase)
    return known & candidates


def harvest(pairs, npcs: set[str]) -> list[tuple[str, str, str]]:
    found: list[tuple[int, str, str, str]] = []

    def add(rank: int, cat: str, en: str, dst: str) -> None:
        en, dst = clean(en), clean(dst)
        if plain_name(en) and dst and "{" not in dst and "\n" not in dst and len(dst) <= 60:
            found.append((rank, cat, en, dst))

    for rel, src, dst, entry in pairs:
        role = (entry or {}).get("role")
        card = CARD.match(src)
        if rel == "quest-name.json":
            add(0, "quest", src, dst)
        elif rel == "discovery-name.json" and not card:
            add(0, "discovery", src, dst)
        elif rel == "npc.json":
            mob = MOB_SRC.match(src)
            shown = MOB_DST.match(dst) if mob else None
            if shown and title_case(mob.group(1)):
                add(2, "mob", mob.group(1), shown.group(1))
            elif not mob and " ".join(tokens(src, keep_case=True)) in npcs and "{" not in src and "\n" not in src and title_case(src):
                add(1, "npc", src, dst)
        elif rel in ("ingredient.json", "material.json") and role == "name":
            add(2, "item", src, dst)
        elif (rel.startswith("gear-") or rel in ("tome.json", "charm.json")) and role == "name":
            add(2, "gear", src, dst)
        elif rel.startswith("ability/") and role == "name":
            add(2, "ability", src, dst)
        if card:
            label = TAIL_LABEL.match(clean(dst)) or HEAD_LABEL.match(clean(dst))
            if label:
                add(1, CARD_LABELS[card.group(2)], card.group(1), label.group(1))

    best: dict[tuple[str, str], tuple[int, str]] = {}
    for rank, cat, en, dst in found:
        held = best.get((cat, en))
        if held is None or rank < held[0]:
            best[(cat, en)] = (rank, dst)
    return [(cat, en, dst) for (cat, en), (_, dst) in best.items()]


def word_uses(texts, wanted: set[str]) -> dict[str, tuple[int, int]]:
    longest = max((len(k.split()) for k in wanted), default=1)
    plain: Counter = Counter()
    capital: Counter = Counter()
    for text in texts:
        words = tokens(text, keep_case=True)
        lower = [w.lower() for w in words]
        for i in range(len(words)):
            lowercase = True
            for n in range(1, min(longest, len(words) - i) + 1):
                lowercase = lowercase and words[i + n - 1] == lower[i + n - 1]
                phrase = " ".join(lower[i:i + n])
                if phrase not in wanted and phrase.endswith("s") and phrase[:-1] in wanted:
                    phrase = phrase[:-1]
                if phrase in wanted:
                    (plain if lowercase else capital)[phrase] += 1
    return {phrase: (n, capital[phrase]) for phrase, n in plain.items()}


def everyday(key: str, loose: bool, uses: dict[str, tuple[int, int]]) -> bool:
    plain, capital = uses.get(key, (0, 0))
    return plain >= 2 and ((loose and " " not in key) or plain * 2 >= capital)


def says(source: str, english: str) -> bool:
    return (" " + english + " ") in source or (" " + english + "s ") in source


def foreign_uses(pairs, names: dict[str, set[str]], dense: bool) -> tuple[Counter, Counter]:
    total: Counter = Counter()
    foreign: Counter = Counter()
    if not names:
        return total, foreign
    lengths = sorted({len(k) for k in names}, reverse=True)
    heads = {k[:2] for k in names}
    longest = max(len(k.split()) for k in names)
    for _, src, dst, _ in pairs:
        if not dst:
            continue
        hits = set()
        if dense:
            text = dense_key(clean(dst))
            if text in names:
                continue
            for i in range(len(text)):
                if text[i:i + 2] in heads or text[i] in names:
                    hits.update(text[i:i + n] for n in lengths if i + n <= len(text) and text[i:i + n] in names)
        else:
            words = tokens(clean(dst))
            if " ".join(words) in names:
                continue
            for i in range(len(words)):
                for n in range(1, min(longest, len(words) - i) + 1):
                    phrase = " ".join(words[i:i + n])
                    if phrase in names:
                        hits.add(phrase)
        if not hits:
            continue
        source = " " + words_key(src) + " "
        for key in hits:
            total[key] += 1
            if not any(says(source, english) for english in names[key]):
                foreign[key] += 1
    return total, foreign


def strong_translation(key: str, dense: bool, loose: bool, total: int, foreign: int, everyday: bool) -> bool:
    if foreign >= 3 and foreign * 2 > total:
        return False
    if dense:
        if len(key) < (4 if loose else 3):
            return False
        return not (len(key) <= 4 and foreign >= 2 and foreign * 2 > total)
    if everyday:
        return False
    words = key.split()
    return len(words) > 1 or len(key) >= (5 if loose else 4)


def strong_english(key: str, loose: bool, everyday: bool) -> bool:
    words = key.split()
    if not words or everyday:
        return False
    return len(words) > 1 or len(key) >= (5 if loose else 4)


def build_language(lang: str, pairs, npcs: set[str], english_uses: dict, mechanics: list) -> dict:
    merged: dict[tuple[str, str], int] = defaultdict(int)
    details: dict[tuple[str, str], list[str]] = {}
    for cat, en, dst in harvest(pairs, npcs):
        if fold(en) == fold(dst) or dense_key(en) == dense_key(dst):
            continue
        merged[(en, dst)] |= 1 << CATS.index(cat)
    for cat, en, dst, desc in mechanics:
        en, dst = clean(en), clean(dst)
        if not en or not dst or "{" in dst or "\n" in dst or fold(en) == fold(dst):
            continue
        merged[(en, dst)] |= 1 << CATS.index(cat)
        if desc and (en, dst) not in details:
            details[(en, dst)] = desc

    dense_names: dict[str, set[str]] = defaultdict(set)
    word_names: dict[str, set[str]] = defaultdict(set)
    for en, dst in merged:
        (dense_names[dense_key(dst)] if is_dense(dst) else word_names[words_key(dst)]).add(words_key(en))
    dense_total, dense_foreign = foreign_uses(pairs, dense_names, True)
    word_total, word_foreign = foreign_uses(pairs, word_names, False)
    word_common = {} if lang in CAPITALISED_NOUNS else word_uses(
        (clean(dst) for _, _, dst, _ in pairs if dst), set(word_names))

    rows = []
    for (en, dst), mask in sorted(merged.items(), key=lambda item: (item[0][0].lower(), item[0][1])):
        loose = all(CATS[i] in LOOSE_CATS for i in range(len(CATS)) if mask >> i & 1)
        english = words_key(en)
        flags = 1 if strong_english(english, loose, everyday(english, loose, english_uses)) else 0
        if is_dense(dst):
            key = dense_key(dst)
            ok = strong_translation(key, True, loose, dense_total[key], dense_foreign[key], False)
        else:
            key = words_key(dst)
            ok = strong_translation(key, False, loose, word_total[key], word_foreign[key], everyday(key, loose, word_common))
        flags |= 2 if ok else 0
        mechanic = any(mask >> CATS.index(c) & 1 for c in MECHANIC_CATS)
        if flags or mechanic:
            row = [mask, en, dst, flags]
            if (en, dst) in details:
                row.append(details[(en, dst)])
            rows.append(row)
    return {"cats": CATS, "rows": rows}


def write_all(tr: Path, out: Path, langs: list[str], root: Path | None = None) -> None:
    mechanics = Mechanics(tr, root or tr.parents[5])
    reference = load_pairs(tr / "zh_tw")
    npcs = known_npcs(reference, npc_candidates(reference))
    every = {lang: load_pairs(tr / lang) for lang in langs}
    english = {words_key(en) for pairs in every.values() for _, en, _ in harvest(pairs, npcs)}
    english_uses = word_uses((src for _, src, _, _ in reference), english)
    for lang in langs:
        table = build_language(lang, every[lang], npcs, english_uses, mechanics.for_language(tr, lang))
        text = json.dumps(table, ensure_ascii=False, separators=(",", ":"))
        (out / f"names-{lang}.json").write_text(text, encoding="utf-8")
        both = sum(1 for row in table["rows"] if row[3] == 3)
        described = sum(1 for row in table["rows"] if len(row) > 4)
        print(f"names-{lang}: {len(table['rows'])} 個名稱（兩邊都比對 {both}、帶說明 {described}）、"
              f"{len(text.encode('utf-8')) // 1024} KB")
