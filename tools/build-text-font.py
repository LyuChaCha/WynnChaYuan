#!/usr/bin/env python3
"""裁出譯文用的思源黑體（Source Han Sans，SIL OFL 1.1）。

F6 →「外觀」→「字型」選思源黑體時，遊戲裡的中日韓字改用這幾顆：

    src/main/resources/assets/wynnchayuan/font/text/wcy-han-sans-tc.ttf   繁中，打進 jar
    src/main/resources/assets/wynnchayuan/font/text/wcy-han-sans-sc.ttf   簡中，打進 jar
    fonts/han-sans/wcy-han-sans-jp.ttf                                    日文，第一次選到才下載
    fonts/han-sans/wcy-han-sans-kr.ttf                                    韓文，第一次選到才下載
    src/main/resources/assets/wynnchayuan/font/text/han-sans.json         檔名、大小、SHA-256

OFL 把「Source」列為保留名稱，裁過的字型不能再叫 Source，所以字型裡的名稱改成 WCY Han Sans，
版權與授權欄位照留。

收的字：該語言語料用到的中日韓字＋常用字表（Big5 一級、GB2312 一級、JIS 第一水準＋假名、
KS X 1001 韓文）＋中日韓標點與全形符號。外框轉成 TrueType（二次曲線），拿掉 hinting 與排版表。
語料多了新字要重跑；TextFontTest 會擋繁簡語料有、字型卻沒收到的字。

用法
----
    pip install fonttools
    python tools/build-text-font.py <放 Adobe 子集 OTF 的資料夾>
    python tools/build-text-font.py --download <下載到哪>

原始字型是 Adobe 的 Region-specific Subset OTF（2.005R 起）：
https://github.com/adobe-fonts/source-han-sans/releases
解開後的 SubsetOTF/{TW,CN,JP,KR}/SourceHanSans??-Medium.otf。
"""
from __future__ import annotations

import argparse
import hashlib
import io
import json
import shutil
import sys
import urllib.request
import zipfile
from pathlib import Path

from fontTools import subset
from fontTools.pens.cu2quPen import Cu2QuPen
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.ttLib import TTFont, newTable

ROOT = Path(__file__).resolve().parent.parent
TRANSLATIONS = ROOT / "src/main/resources/assets/wynnchayuan/translations"
JAR_DIR = ROOT / "src/main/resources/assets/wynnchayuan/font/text"
REPO_DIR = ROOT / "fonts/han-sans"
RELEASE = "https://github.com/adobe-fonts/source-han-sans/releases/download/2.005R/"
WEIGHT = "Medium"

REGIONS = {
    "tc": {"adobe": "TW", "zip": "20_SourceHanSansTW.zip", "lang": "zh_tw", "in_jar": True},
    "sc": {"adobe": "CN", "zip": "19_SourceHanSansCN.zip", "lang": "zh_cn", "in_jar": True},
    "jp": {"adobe": "JP", "zip": "17_SourceHanSansJP.zip", "lang": "ja_jp", "in_jar": False},
    "kr": {"adobe": "KR", "zip": "18_SourceHanSansKR.zip", "lang": "ko_kr", "in_jar": False},
}


def swappable(cp: int) -> bool:
    return (0x2E80 <= cp <= 0x9FFF or 0x1100 <= cp <= 0x11FF or 0xA960 <= cp <= 0xA97F
            or 0xAC00 <= cp <= 0xD7FF or 0xF900 <= cp <= 0xFAFF or 0xFE30 <= cp <= 0xFE4F
            or 0xFF01 <= cp <= 0xFFEF or 0x20000 <= cp <= 0x3FFFF)


def walk(value, out: set[int]) -> None:
    if isinstance(value, str):
        out.update(ord(c) for c in value if swappable(ord(c)))
    elif isinstance(value, dict):
        for v in value.values():
            walk(v, out)
    elif isinstance(value, list):
        for v in value:
            walk(v, out)


def corpus(lang: str) -> set[int]:
    out: set[int] = set()
    for p in sorted((TRANSLATIONS / lang).rglob("*.json")):
        walk(json.loads(p.read_text(encoding="utf-8")), out)
    return out


def legacy(encoding: str, highs, lows) -> set[int]:
    out = set()
    for hi in highs:
        for lo in lows:
            try:
                ch = bytes([hi, lo]).decode(encoding)
            except UnicodeDecodeError:
                continue
            if len(ch) == 1:
                out.add(ord(ch))
    return out


def common(region: str) -> set[int]:
    big5_lows = list(range(0x40, 0x7F)) + list(range(0xA1, 0xFF))
    if region == "tc":
        return legacy("big5", range(0xA4, 0xC6), big5_lows) | legacy("big5", [0xC6], range(0x40, 0x7F))
    if region == "sc":
        return legacy("gb2312", range(0xB0, 0xD8), range(0xA1, 0xFF))
    if region == "jp":
        return (legacy("shift_jis", range(0x88, 0x99), range(0x40, 0xFD))
                | set(range(0x3041, 0x3097)) | set(range(0x30A1, 0x30FB)))
    return legacy("euc_kr", range(0xB0, 0xC9), range(0xA1, 0xFF))


def punctuation() -> set[int]:
    return set(range(0x3000, 0x3040)) | set(range(0xFF01, 0xFF5F))


def to_truetype(font: TTFont) -> None:
    order = font.getGlyphOrder()
    glyphs = font.getGlyphSet()
    outlines = {}
    for name in order:
        pen = TTGlyphPen(glyphs)
        glyphs[name].draw(Cu2QuPen(pen, 1.0, reverse_direction=True))
        outlines[name] = pen.glyph()
    font["glyf"] = newTable("glyf")
    font["glyf"].glyphOrder = order
    font["glyf"].glyphs = outlines
    font["loca"] = newTable("loca")
    font["head"].glyphDataFormat = 0
    maxp = font["maxp"]
    maxp.tableVersion = 0x00010000
    for field in ("maxZones", "maxTwilightPoints", "maxStorage", "maxFunctionDefs",
                  "maxInstructionDefs", "maxStackElements", "maxSizeOfInstructions",
                  "maxComponentElements", "maxPoints", "maxContours", "maxCompositePoints",
                  "maxCompositeContours", "maxComponentDepth"):
        setattr(maxp, field, 0)
    maxp.maxZones = 1
    del font["CFF "]
    font["post"].formatType = 3.0
    font.sfntVersion = "\x00\x01\x00\x00"
    font["glyf"].compile(font)
    maxp.recalc(font)


def rename(font: TTFont, region: str) -> None:
    family = f"WCY Han Sans {region.upper()}"
    names = {1: family, 2: WEIGHT, 3: f"WCYHanSans{region.upper()}-{WEIGHT};2.005",
             4: f"{family} {WEIGHT}", 6: f"WCYHanSans{region.upper()}-{WEIGHT}"}
    table = font["name"]
    table.names = [n for n in table.names if n.nameID in (0, 5, 13, 14)]
    for name_id, text in names.items():
        table.setName(text, name_id, 3, 1, 0x409)
    table.setName("Based on Adobe Source Han Sans, subset for WynnChaYuan", 10, 3, 1, 0x409)


def build(source: Path, wanted: set[int], region: str) -> tuple[bytes, list[int]]:
    font = TTFont(source)
    cmap = font.getBestCmap()
    keep = sorted(c for c in wanted if c in cmap)
    lacking = sorted(c for c in wanted if c not in cmap)
    options = subset.Options()
    options.layout_features = []
    options.hinting = False
    options.notdef_outline = True
    options.name_IDs = ["*"]
    options.drop_tables += ["GSUB", "GPOS", "GDEF", "BASE", "VORG", "vhea", "vmtx", "DSIG", "meta"]
    cutter = subset.Subsetter(options)
    cutter.populate(unicodes=keep)
    cutter.subset(font)
    to_truetype(font)
    rename(font, region)
    out = io.BytesIO()
    font.save(out)
    return out.getvalue(), lacking


def download(target: Path) -> None:
    target.mkdir(parents=True, exist_ok=True)
    for spec in REGIONS.values():
        archive = target / spec["zip"]
        if not archive.exists():
            print("下載", spec["zip"])
            request = urllib.request.Request(RELEASE + spec["zip"], headers={"User-Agent": "font-build"})
            with urllib.request.urlopen(request) as response, archive.open("wb") as out:
                shutil.copyfileobj(response, out)
        with zipfile.ZipFile(archive) as z:
            for name in z.namelist():
                if name.endswith(f"-{WEIGHT}.otf") or name.endswith("LICENSE.txt"):
                    z.extract(name, target)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("source", type=Path)
    parser.add_argument("--download", action="store_true")
    args = parser.parse_args()
    if args.download:
        download(args.source)
    manifest = {"_note": "build-text-font.py 產生，別手改。inJar=false 的檔放在 repo 的 fonts/han-sans/，遊戲第一次用到才下載。",
                "source": "Adobe Source Han Sans 2.005R " + WEIGHT + " (SIL OFL 1.1)",
                "files": {}}
    JAR_DIR.mkdir(parents=True, exist_ok=True)
    REPO_DIR.mkdir(parents=True, exist_ok=True)
    total_jar = 0
    for region, spec in REGIONS.items():
        otf = args.source / f"SubsetOTF/{spec['adobe']}/SourceHanSans{spec['adobe']}-{WEIGHT}.otf"
        used = corpus(spec["lang"])
        data, lacking = build(otf, used | common(region) | punctuation(), region)
        missing_corpus = sorted(c for c in lacking if c in used)
        name = f"wcy-han-sans-{region}.ttf"
        (JAR_DIR if spec["in_jar"] else REPO_DIR).joinpath(name).write_bytes(data)
        manifest["files"][region] = {
            "file": name,
            "size": len(data),
            "sha256": hashlib.sha256(data).hexdigest(),
            "inJar": spec["in_jar"],
            "unavailable": "".join(chr(c) for c in missing_corpus),
        }
        if spec["in_jar"]:
            total_jar += len(data)
        print(f"{region}: {len(data):,} bytes，語料 {len(used)} 字，字型沒有的 {len(missing_corpus)} 字")
    (JAR_DIR / "han-sans.json").write_text(
        json.dumps(manifest, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    licence = next(args.source.rglob("LICENSE.txt"), None)
    if licence:
        shutil.copyfile(licence, JAR_DIR / "OFL-han-sans.txt")
        shutil.copyfile(licence, REPO_DIR / "LICENSE.txt")
    print(f"打進 jar 的字型共 {total_jar:,} bytes（未壓縮）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
