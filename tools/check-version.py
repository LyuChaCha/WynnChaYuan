#!/usr/bin/env python3
"""version.json 有沒有跟著版本號一起更新。

為什麼要擋
----------
``version.json`` 是「現在最新是哪一版」的線上真相：模組啟動時讀它，不一樣就
告訴玩家有新版可以更新（見 ``Releases``）。所以它一旦忘了改，後果是**沉默的**
——玩家永遠不會被通知，而沒有任何東西會壞掉、沒有任何紅燈會亮。

同一份也負責 F6 的「本版更新內容」。少了這一版的 ``notes``，那個畫面就是一句
「這一版沒有附更新說明」——不會當掉，只是空的。

三件事都是「忘了做也不會壞」的那一類，所以只能靠檢查擋。

版本線
------
``latestByMc`` 是每條 Minecraft 版本線各自的最新版，模組照自己跑的那條線讀。
``latest`` 留給只認得這個欄位的舊版：1.0.11（含）以前的 1.21.11，以及 1.0.11 的
26.4（它照 ``latest`` 去下載 ``+mc26.4`` 那一顆）。所以 ``latest`` 只能填兩條線
都有發的版本，不能比任何一條線新；只發一條線時 ``latest`` 不要動。這次發的
``mod_version`` 至少要是其中一條線的值；只發一條線時，另一條照舊不動。

用法：
    python tools/check-version.py
"""

from __future__ import annotations

import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
VERSION_FILE = ROOT / "version.json"
GRADLE = ROOT / "gradle.properties"

# 版本號的寫法：0.1.0 或 0.1.0_1（1.0.0 之後照舊）。見 CHANGELOG.md 開頭。
SHAPE = re.compile(r"^\d+\.\d+\.\d+(?:_\d+)?$")

# 已知的 Minecraft 版本線
LINES = ("1.21.11", "26.4")
LEGACY = "1.21.11"


def mod_version() -> str | None:
    for line in GRADLE.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if line.startswith("mod_version="):
            return line.split("=", 1)[1].strip()
    return None


def _number(part: str) -> int:
    try:
        return int(part)
    except ValueError:
        return 0


def compare(a: str, b: str) -> int:
    """照 Java 的 Releases.compare：數字段逐段比，_N 是更小的修補。"""
    left = [_number(p) for p in re.split(r"[._]", a)]
    right = [_number(p) for p in re.split(r"[._]", b)]
    size = max(len(left), len(right))
    left += [0] * (size - len(left))
    right += [0] * (size - len(right))
    return (left > right) - (left < right)


def check_notes(notes: dict, version: str, problems: list[str]) -> None:
    if version not in notes:
        problems.append(
            f"version.json 的 notes 少了 {version!r} 那一版 —— "
            f"F6 的「本版更新內容」會是空的")
        return
    one = notes[version]
    if not isinstance(one, dict):
        problems.append(f"notes[{version!r}] 不是物件")
        return
    if not str(one.get("headline", "")).strip():
        problems.append(f"notes[{version!r}] 少了 headline")
    if not one.get("items"):
        problems.append(f"notes[{version!r}] 少了 items")
    # 繁中與簡中各要有一份，條數跟預設（英文）那一份一樣。
    # 少了哪一種，F6「更新說明」切到那個語言就是整頁英文——0.2.8 到 1.0.1_1
    # 連續八版只寫了繁中，簡中的分頁一直是英文（使用者 2026-10-12 回報）。
    for lang in ("zh_tw", "zh_cn"):
        own = one.get(lang)
        if not isinstance(own, dict):
            problems.append(f"notes[{version!r}] 少了 {lang} 那一份")
            continue
        if not str(own.get("headline", "")).strip():
            problems.append(f"notes[{version!r}][{lang!r}] 少了 headline")
        if len(own.get("items") or []) != len(one.get("items") or []):
            problems.append(
                f"notes[{version!r}][{lang!r}] 有 {len(own.get('items') or [])} 條，"
                f"預設那一份是 {len(one.get('items') or [])} 條 —— 兩邊要一樣多")


def check_lines(data: dict, running: str, problems: list[str]) -> dict[str, str]:
    by_mc = data.get("latestByMc")
    if not isinstance(by_mc, dict):
        problems.append(
            "version.json 少了 latestByMc（或不是物件）—— "
            "模組照版本線讀這個欄位，少了它 1.21.11 以外的玩家永遠不會被通知")
        return {}

    lines: dict[str, str] = {}
    for line, version in by_mc.items():
        if line not in LINES:
            problems.append(
                f"latestByMc 有不認得的版本線 {line!r}（只收 {', '.join(LINES)}）")
            continue
        if not isinstance(version, str) or not SHAPE.match(version):
            problems.append(
                f"latestByMc[{line!r}] 是 {version!r}，不符合版本號的寫法（0.1.0 或 0.1.0_1）")
            continue
        lines[line] = version

    if LEGACY not in by_mc:
        problems.append(
            f"latestByMc 少了 {LEGACY!r} 那一條 —— 已經發出去的版本都在這條線上")

    latest = data.get("latest", "")
    if not isinstance(latest, str) or not SHAPE.match(latest):
        problems.append(f"latest 是 {latest!r}，不符合版本號的寫法（0.1.0 或 0.1.0_1）")
    else:
        for line, version in lines.items():
            if compare(latest, version) > 0:
                problems.append(
                    f"latest 是 {latest!r}，比 latestByMc[{line!r}] 的 {version!r} 新 —— "
                    f"舊版只讀 latest，會叫 {line} 的玩家去下載那條線沒有的檔；只發一條線時 latest 不要動")

    if lines and running not in lines.values():
        problems.append(
            f"gradle.properties 的 mod_version 是 {running!r}，latestByMc 裡沒有任何一條線是這一版 —— "
            f"發了新版要把那條線改成 {running!r}，不然玩家不會被通知")
    return lines


def main() -> int:
    problems: list[str] = []

    running = mod_version()
    if not running:
        print("gradle.properties 裡找不到 mod_version")
        return 1

    try:
        data = json.loads(VERSION_FILE.read_text(encoding="utf-8"))
    except Exception as e:                                  # noqa: BLE001
        print(f"version.json 讀不起來：{e}")
        return 1
    if not isinstance(data, dict):
        print("version.json 最外層不是物件")
        return 1

    if not SHAPE.match(running):
        problems.append(
            f"版本號 {running!r} 不符合版本號的寫法（0.1.0 或 0.1.0_1）")

    lines = check_lines(data, running, problems)

    notes = data.get("notes", {})
    if not isinstance(notes, dict):
        problems.append("version.json 的 notes 不是物件")
        notes = {}
    latest = data.get("latest", "")
    for version in dict.fromkeys([running, *lines.values(), *([latest] if isinstance(latest, str) else [])]):
        check_notes(notes, version, problems)

    download = data.get("download", {})
    if not isinstance(download, dict):
        problems.append("download 不是物件")
        download = {}
    for key in ("curseforge", "modrinth", "github"):
        url = download.get(key, "")
        if url and not str(url).startswith("https://"):
            problems.append(f"download.{key} 不是 https 開頭：{url!r}")
    if not any(download.get(k) for k in ("curseforge", "modrinth", "github")):
        problems.append("download 裡一個下載頁都沒有")

    if problems:
        for p in problems:
            print(f"  [錯誤] {p}")
        print(f"\nversion.json：{len(problems)} 個問題")
        return 1
    per_line = "、".join(f"{line} → {version}" for line, version in lines.items())
    print(f"version.json 跟 mod_version（{running}）一致（{per_line}），"
          f"更新說明 {len(notes[running].get('items', []))} 條")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
