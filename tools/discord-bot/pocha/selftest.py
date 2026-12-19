from __future__ import annotations

import platform
import time

import aiohttp
import discord

from .config import Config
from .gemini import Gemini, GeminiError


async def selftest(config: Config) -> int:
    print(f"Python {platform.python_version()}，discord.py {discord.__version__}，aiohttp {aiohttp.__version__}")
    print(f"GEMINI_API_KEY：{'有填' if config.gemini_key else '沒填'}；DISCORD_TOKEN：{'有填' if config.discord_token else '沒填'}；"
          f"ALLOWED_GUILD_IDS：{len(config.allowed_guilds)} 個")
    if not config.gemini_key:
        return 1
    gemini = Gemini(config.gemini_key, config.gemini_model, config.gemini_chat_model)
    failed = 0
    targets = [("GEMINI_MODEL", config.gemini_model)]
    if config.gemini_chat_model != config.gemini_model:
        targets.append(("GEMINI_CHAT_MODEL", config.gemini_chat_model))
    for label, model in targets:
        for chat_style, kind in ((False, "最小請求"), (True, "閒聊設定")):
            started = time.monotonic()
            try:
                text = await gemini.probe(model, chat_style)
                outcome = f"HTTP 200，回覆：{text.strip()[:80]}"
            except GeminiError as error:
                failed += 1
                outcome = error.describe()
            elapsed = (time.monotonic() - started) * 1000
            print(f"{label}={model}　{kind}：{elapsed:.0f} ms　{outcome}")
    return 1 if failed else 0
