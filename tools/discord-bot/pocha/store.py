from __future__ import annotations

import json
import logging
import time
from pathlib import Path

import aiohttp

from .names import LANGS, NameBook, load_book

log = logging.getLogger("pocha.names")

USER_AGENT = "WynnChaYuan-Pocha/1.0"
REFRESH_SECONDS = 24 * 3600


class NameStore:
    def __init__(self, url_template: str, folder: Path):
        self.url_template = url_template
        self.folder = folder
        self.book = NameBook({})
        self.loaded_at = 0.0

    def load_cached(self) -> None:
        self.folder.mkdir(parents=True, exist_ok=True)
        self.book = load_book(self.folder)
        if self.book:
            log.info("名稱表從快取載入：%s", ", ".join(self.book.tables))

    def stale(self) -> bool:
        return time.time() - self.loaded_at > REFRESH_SECONDS

    async def refresh(self) -> None:
        self.folder.mkdir(parents=True, exist_ok=True)
        got = 0
        timeout = aiohttp.ClientTimeout(total=60)
        async with aiohttp.ClientSession(timeout=timeout, headers={"user-agent": USER_AGENT}) as session:
            for lang in LANGS:
                url = self.url_template.format(lang=lang)
                try:
                    async with session.get(url) as res:
                        if res.status != 200:
                            log.warning("名稱表 %s 抓不到（HTTP %s），先用快取", lang, res.status)
                            continue
                        data = json.loads(await res.text())
                except (aiohttp.ClientError, TimeoutError, ValueError) as error:
                    log.warning("名稱表 %s 抓不到（%s），先用快取", lang, error)
                    continue
                if not isinstance(data.get("rows"), list):
                    continue
                (self.folder / f"names-{lang}.json").write_text(json.dumps(data, ensure_ascii=False), encoding="utf-8")
                got += 1
        self.loaded_at = time.time()
        self.book = load_book(self.folder)
        log.info("名稱表更新了 %d 個語言，現在有：%s", got, ", ".join(self.book.tables) or "（沒有）")
