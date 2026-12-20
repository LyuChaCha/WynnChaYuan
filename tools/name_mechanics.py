"""名稱表裡的遊戲機制：Major ID、意象、技能、詞條、流派、技能術語，以及它們的說明。

name_table.py 呼叫這支。結構（哪個名稱配哪幾段說明）一律從 zh_tw 讀，
各語言再拿說明的原文去自己那份檔案查譯文，所以只要那個語言有翻就有說明。
Major ID 的說明在語料裡多半跟名稱斷了連結（鍵被重新編號），對應關係從官方 CDN 補。
"""
from __future__ import annotations

import importlib.util
import json
import re
from collections import defaultdict
from pathlib import Path

DESC_LIMIT = 420
PLACEHOLDER = re.compile(r"\{~(\d*)\}")
NUMBER = re.compile(r"\d+(?:[.,]\d+)*%?")
MARKUP = re.compile(r"\{c\d*\}|\{/\}|\{c:[a-z_]+\}|\{#\}|\{u\}|\{p\}")
CLOSE = re.compile("[\u3000-\u303f\u3040-\u30ff\u3400-\u9fff\uff00-\uffef\u0e00-\u0e7f]")
STAT_LINE = re.compile(r"^(.+?) \{#\}[+-]?\{~")


def _entries(path: Path) -> list[dict]:
    if not path.is_file():
        return []
    data = json.loads(path.read_text(encoding="utf-8-sig"))
    if isinstance(data.get("entries"), dict):
        return [e for e in data["entries"].values() if isinstance(e, dict)]
    return [{"src": k, "dst": v} for k, v in data.items() if isinstance(v, str) and not k.startswith("_")]


def _render(text: str, raw: str | None) -> str:
    numbers = NUMBER.findall(raw or "")
    order = iter(range(len(numbers)))

    def number(match: re.Match) -> str:
        index = int(match.group(1)) - 1 if match.group(1) else next(order, -1)
        return numbers[index] if 0 <= index < len(numbers) else "N"

    text = PLACEHOLDER.sub(number, MARKUP.sub("", text))
    text = re.sub(r"(\S?)\s*\n\s*(\S?)", lambda m: m.group(1) + ("" if CLOSE.search(m.group(1) + m.group(2)) else " ") + m.group(2), text)
    return re.sub(r"\s{2,}", " ", text).strip()


def _join(parts: list[str]) -> str:
    text = " ".join(p for p in parts if p)
    return text if len(text) <= DESC_LIMIT else text[:DESC_LIMIT - 1].rstrip() + "…"


def _cdn_major_ids(root: Path) -> dict[str, str]:
    script = root / "tools" / "fetch-majorids.py"
    try:
        spec = importlib.util.spec_from_file_location("fetch_majorids", script)
        module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(module)
        return module.fetch()
    except Exception as error:
        print(f"Major ID 的 CDN 對應抓不到（{error}），只用語料裡的 名稱::desc")
        return {}


class Mechanics:
    def __init__(self, tr: Path, root: Path):
        base = tr / "zh_tw"
        self.items: list[tuple[str, str, str, list[tuple[str, str | None]]]] = []
        self._major_ids(base, _cdn_major_ids(root))
        self._aspects(base)
        self._abilities(base)
        self._labels(base)

    def _add(self, cat: str, file: str, name: str, descs: list[tuple[str, str | None]]) -> None:
        self.items.append((cat, file, name, descs))

    def _major_ids(self, base: Path, cdn: dict[str, str]) -> None:
        entries = _entries(base / "major-id.json")
        raw_of = {e["src"]: e.get("_raw") for e in entries if e.get("role") == "desc"}
        linked = {e["src"]: e for e in entries if e.get("role") == "desc"}
        by_key = {}
        data = json.loads((base / "major-id.json").read_text(encoding="utf-8-sig"))["entries"]
        for key, entry in data.items():
            if key.endswith("::desc"):
                by_key[key[:-6]] = entry.get("src", "")
        for entry in entries:
            if entry.get("role") != "name":
                continue
            name = entry["src"]
            desc = cdn.get(name) or by_key.get(name, "")
            self._add("majorid", "major-id.json", name, [(desc, raw_of.get(desc))] if desc in linked else [])

    def _aspects(self, base: Path) -> None:
        lines: dict[str, list[str]] = defaultdict(list)
        for entry in _entries(base / "aspect-desc.json"):
            if entry.get("aspect"):
                lines[entry["aspect"]].append(entry["src"])
        for entry in _entries(base / "aspect.json"):
            if entry.get("role") == "name":
                self._add("aspect", "aspect.json", entry["src"], [(s, None) for s in lines.get(entry["src"], [])[:4]])

    def _abilities(self, base: Path) -> None:
        for path in sorted((base / "ability").glob("*.json")):
            rel = f"ability/{path.name}"
            descs: dict[str, list[tuple[str, str | None]]] = defaultdict(list)
            names = []
            for entry in _entries(path):
                if entry.get("role") == "desc":
                    for ctx in entry.get("ctx") or []:
                        descs[ctx.split("/", 1)[-1]].append((entry["src"], entry.get("_raw")))
                elif entry.get("role") == "name":
                    names.append(entry["src"])
            for name in dict.fromkeys(names):
                self._add("ability", rel, name, descs.get(name, [])[:3])
        for entry in _entries(base / "ability-terms.json"):
            if entry["src"] and entry["dst"]:
                self._add("term", "ability-terms.json", entry["src"], [])

    def _labels(self, base: Path) -> None:
        for entry in _entries(base / "ability-labels.json"):
            if entry["src"].endswith(" Archetype") and entry["dst"]:
                self._add("archetype", "ability-labels.json", entry["src"], [])
        labels = {e["src"] for e in _entries(base / "ui-labels.json") if e["dst"]}
        stats = set()
        for path in sorted(base.glob("*.json")):
            for entry in _entries(path):
                match = STAT_LINE.match(entry.get("src", ""))
                if match and match.group(1) in labels:
                    stats.add(match.group(1))
        for name in sorted(stats):
            self._add("identification", "ui-labels.json", name, [])

    def for_language(self, tr: Path, lang: str) -> list[tuple[str, str, str, list[str] | None]]:
        base = tr / lang
        lookup: dict[str, dict[str, str]] = {}

        def table(file: str) -> dict[str, str]:
            if file not in lookup:
                lookup[file] = {e["src"]: e.get("dst") or "" for e in _entries(base / file)}
            return lookup[file]

        desc_file = {"majorid": "major-id.json", "aspect": "aspect-desc.json"}
        found = []
        for cat, file, name, descs in self.items:
            dst = table(file).get(name, "")
            if not dst:
                continue
            if cat == "archetype":
                name = name[: -len(" Archetype")]
            source = table(desc_file.get(cat, file))
            english = _join([_render(src, raw) for src, raw in descs])
            local = _join([_render(source.get(src, ""), raw) for src, raw in descs if source.get(src)])
            found.append((cat, name, dst, [english, local] if english else None))
        return found
