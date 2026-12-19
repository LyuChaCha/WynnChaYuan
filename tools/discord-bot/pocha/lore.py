from __future__ import annotations

import json
import logging
import re
from dataclasses import dataclass
from pathlib import Path

import aiohttp

from .names import fold
from .store import USER_AGENT

log = logging.getLogger("pocha.lore")

LISTING = "https://api.github.com/repos/LyuChaCha/WynnChaYuan/contents/docs/lore"
RAW = "https://raw.githubusercontent.com/LyuChaCha/WynnChaYuan/main/{path}"
PAGE = "https://github.com/LyuChaCha/WynnChaYuan/blob/main/{path}"
GLOSSARY = "GLOSSARY.md"
TABLE_ROW = re.compile(r"^\|(.+)\|\s*$")
HEADING = re.compile(r"^(#{1,4})\s+(.*)$")
SKIP_HEADINGS = re.compile(r"出處|語料問題|发现的语料")
CHUNK_LIMIT = 2400
HAN = re.compile(r"[\u3400-\u9fff]")
ENGLISH = re.compile(r"[A-Za-z][A-Za-z']{2,}")
FILLER = re.compile(r"是什麼|是什么|是誰|是谁|叫什麼|叫什么|什麼|什么|中文|英文|譯名|译名|請問|请问|一下|哪個|哪个|為什麼|为什么|嗎|吗|呢|的|了|啊|吧|是")
STOP = {"the", "and", "what", "who", "is", "are", "was", "about", "this", "that", "with", "for", "does", "how", "why"}


@dataclass(frozen=True)
class Passage:
    file: str
    trail: str
    text: str

    def link(self) -> str:
        return PAGE.format(path=self.file if self.file == GLOSSARY else f"docs/lore/{self.file}")


@dataclass(frozen=True)
class Term:
    en: str
    zh: str
    note: str
    file: str


def table_terms(file: str, text: str) -> list[Term]:
    terms = []
    for line in text.splitlines():
        row = TABLE_ROW.match(line.strip())
        if not row:
            continue
        cells = [re.sub(r"\*\*|`|\[([^\]]*)\]\([^)]*\)", r"\1", c).strip() for c in row.group(1).split("|")]
        if len(cells) < 2 or set(cells[0]) <= set("-: "):
            continue
        en, zh = cells[0], cells[1]
        if not ENGLISH.search(en) or HAN.search(en) or not HAN.search(zh) or len(en) > 60 or len(zh) > 40:
            continue
        note = cells[2] if len(cells) > 2 else ""
        for name in re.split(r"[／/]", en):
            name = name.strip()
            if name:
                terms.append(Term(name, zh, note[:160], file))
    return terms


def split_markdown(file: str, text: str) -> list[Passage]:
    passages: list[Passage] = []
    trail: list[str] = []
    body: list[str] = []

    def flush() -> None:
        content = "\n".join(body).strip()
        body.clear()
        if not content or any(SKIP_HEADINGS.search(h) for h in trail):
            return
        label = " › ".join(trail[-2:])
        while content:
            piece, content = content[:CHUNK_LIMIT], content[CHUNK_LIMIT:]
            passages.append(Passage(file, label, piece))

    for line in text.splitlines():
        heading = HEADING.match(line)
        if heading:
            flush()
            depth = len(heading.group(1))
            trail[:] = trail[:depth - 1] + [heading.group(2).strip()]
            continue
        body.append(line)
    flush()
    return passages


class Lore:
    def __init__(self, passages: list[Passage] | None = None, terms: list[Term] | None = None):
        self.passages = passages or []
        self.terms = terms or []
        self.folded = [fold(p.trail + "\n" + p.text) for p in self.passages]

    @classmethod
    def from_folder(cls, folder: Path) -> "Lore":
        passages, terms = [], []
        for path in sorted(folder.glob("*.md")):
            text = path.read_text(encoding="utf-8")
            terms.extend(table_terms(path.name, text))
            if path.name != GLOSSARY:
                passages.extend(split_markdown(path.name, text))
        return cls(passages, terms)

    def find_terms(self, term: str, limit: int = 6) -> list[Term]:
        key = fold(term).strip()
        if not key:
            return []
        exact, partial, seen = [], [], set()
        for item in self.terms:
            en, zh = fold(item.en), fold(item.zh)
            if key in (en, en.rstrip("s"), zh) or key + "s" == en:
                bucket = exact
            elif (len(key) >= 4 and re.search(rf"(?<![a-z]){re.escape(key)}s?(?![a-z])", en)) or (HAN.search(key) and len(key) >= 2 and key in zh):
                bucket = partial
            else:
                continue
            if (item.en, item.zh) not in seen:
                seen.add((item.en, item.zh))
                bucket.append(item)
        return (exact + partial)[:limit]

    def search(self, question: str, names: list[str], limit: int = 4) -> list[Passage]:
        weights: dict[str, float] = {}
        for name in names:
            if name and len(fold(name)) >= 2:
                weights[fold(name)] = 6
        question = FILLER.sub(" ", question)
        text = fold(question)
        for word in ENGLISH.findall(text):
            if word not in STOP:
                weights.setdefault(word, 2)
        for run in re.findall(r"[\u3400-\u9fff]+", question):
            if len(run) >= 2:
                weights.setdefault(fold(run), 4)
            for i in range(len(run) - 1):
                weights.setdefault(fold(run[i:i + 2]), 0.5)
        scored = []
        for index, body in enumerate(self.folded):
            score = sum(weight * min(body.count(term), 4) for term, weight in weights.items())
            trail = fold(self.passages[index].trail)
            score += sum(weight * 3 for term, weight in weights.items() if weight >= 2 and term in trail)
            if score >= 8:
                scored.append((score, index))
        scored.sort(reverse=True)
        return [self.passages[i] for _, i in scored[:limit]]


class LoreStore:
    def __init__(self, folder: Path, local: Path | None = None):
        self.folder = folder
        self.local = local
        self.lore = Lore()

    def load_cached(self) -> None:
        source = self.local if self.local and self.local.is_dir() else self.folder
        if source.is_dir():
            self.lore = Lore.from_folder(source)
            log.info("劇情資料：%d 段（%s）", len(self.lore.passages), source)

    async def refresh(self) -> None:
        if self.local and self.local.is_dir():
            self.load_cached()
            return
        self.folder.mkdir(parents=True, exist_ok=True)
        timeout = aiohttp.ClientTimeout(total=90)
        try:
            async with aiohttp.ClientSession(timeout=timeout, headers={"user-agent": USER_AGENT}) as session:
                async with session.get(LISTING) as res:
                    listing = json.loads(await res.text()) if res.status == 200 else []
                files = [f"docs/lore/{item['name']}" for item in listing
                         if isinstance(item, dict) and str(item.get("name", "")).endswith(".md")]
                for path in [*files, GLOSSARY] if files else []:
                    async with session.get(RAW.format(path=path)) as res:
                        if res.status == 200:
                            (self.folder / Path(path).name).write_text(await res.text(), encoding="utf-8", newline="\n")
        except (aiohttp.ClientError, TimeoutError, ValueError) as error:
            log.warning("劇情資料抓不到（%s），先用快取", error)
        self.load_cached()
