#!/usr/bin/env python3
"""產生譯文字型的預熱字表（assets/wynnchayuan/font/text/warm.json）。

換成 TTF 字型之後，每個字第一次出現要先用 FreeType 畫成點陣、再貼上字型貼圖。
背包一打開就冒出幾百個沒畫過的字，全擠在同一格畫面裡做，就會卡一下。
所以遊戲換好字型後，會在背景照這份字表先把常用字畫好，再分幾格畫面慢慢貼上去。

字表照語料裡的出現次數排，最常用的在前面；每個地區（tc／sc／jp／kr）各一份。
語料多了很多新字再重跑；TextFontTest 會擋字表涵蓋率掉到太低的情況。

用法
----
    python tools/font-warm-list.py
"""
from __future__ import annotations

import collections
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
TRANSLATIONS = ROOT / "src/main/resources/assets/wynnchayuan/translations"
OUT = ROOT / "src/main/resources/assets/wynnchayuan/font/text/warm.json"
LIMIT = 3000
REGIONS = {"tc": "zh_tw", "sc": "zh_cn", "jp": "ja_jp", "kr": "ko_kr"}


def swappable(cp: int) -> bool:
    return (0x2E80 <= cp <= 0x9FFF or 0x1100 <= cp <= 0x11FF or 0xA960 <= cp <= 0xA97F
            or 0xAC00 <= cp <= 0xD7FF or 0xF900 <= cp <= 0xFAFF or 0xFE30 <= cp <= 0xFE4F
            or 0xFF01 <= cp <= 0xFFEF or 0x20000 <= cp <= 0x3FFFF)


def walk(value, out: collections.Counter) -> None:
    if isinstance(value, str):
        out.update(c for c in value if swappable(ord(c)))
    elif isinstance(value, dict):
        for k, v in value.items():
            if k not in ("src", "_meta", "_note"):
                walk(v, out)
    elif isinstance(value, list):
        for v in value:
            walk(v, out)


def ranked(lang: str) -> str:
    counts: collections.Counter = collections.Counter()
    for p in sorted((TRANSLATIONS / lang).rglob("*.json")):
        walk(json.loads(p.read_text(encoding="utf-8")), counts)
    order = sorted(counts, key=lambda c: (-counts[c], ord(c)))
    return "".join(order[:LIMIT])


def main() -> int:
    out = {"_note": "font-warm-list.py 產生，別手改。每個地區照語料出現次數排的常用字，遊戲換字型後先在背景畫好。"}
    for region, lang in REGIONS.items():
        out[region] = ranked(lang)
        print(f"{region}: {len(out[region])} 字")
    OUT.write_text(json.dumps(out, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    return 0


if __name__ == "__main__":
    sys.exit(main())
