from __future__ import annotations

import os
import re
from dataclasses import dataclass
from pathlib import Path

DEFAULT_MODEL = "gemini-3.5-flash-lite"
DEFAULT_CHAT_MODEL = "gemini-3.8-flash"
DEFAULT_NAMES_URL = "https://raw.githubusercontent.com/LyuChaCha/WynnChaYuan/translate-index/names-{lang}.json"
DEFAULT_WAKE = "破茶,胖呆,嚕茶,綠茶,魯茶,盧茶,LuCha,LyuCha"
DEFAULT_CASUAL_WAKE = "綠茶"


def _list(value: str) -> list[str]:
    return [part.strip() for part in re.split(r"[,，\s]+", value or "") if part.strip()]


@dataclass(frozen=True)
class Config:
    discord_token: str
    gemini_key: str
    gemini_model: str
    gemini_chat_model: str
    allowed_guilds: frozenset[int]
    wake_names: list[str]
    casual_wake_names: list[str]
    idle_minutes: int
    names_url: str
    data_dir: Path
    lore_dir: Path | None

    @classmethod
    def from_env(cls, home: Path) -> "Config":
        guilds = frozenset(int(g) for g in _list(os.getenv("ALLOWED_GUILD_IDS", "")) if g.isdigit())
        lore = os.getenv("LORE_DIR", "").strip()
        idle = os.getenv("IDLE_MINUTES", "30").strip()
        return cls(
            discord_token=os.getenv("DISCORD_TOKEN", "").strip(),
            gemini_key=os.getenv("GEMINI_API_KEY", "").strip(),
            gemini_model=os.getenv("GEMINI_MODEL", "").strip() or DEFAULT_MODEL,
            gemini_chat_model=os.getenv("GEMINI_CHAT_MODEL", "").strip() or DEFAULT_CHAT_MODEL,
            allowed_guilds=guilds,
            wake_names=_list(os.getenv("WAKE_NAMES", "")) or _list(DEFAULT_WAKE),
            casual_wake_names=_list(os.getenv("CASUAL_WAKE_NAMES", DEFAULT_CASUAL_WAKE)),
            idle_minutes=int(idle) if idle.isdigit() and int(idle) > 0 else 30,
            names_url=os.getenv("NAMES_URL", "").strip() or DEFAULT_NAMES_URL,
            data_dir=home / "data",
            lore_dir=(home / lore) if lore else None,
        )

    def problems(self) -> list[str]:
        missing = []
        if not self.discord_token:
            missing.append("DISCORD_TOKEN 沒填")
        if not self.gemini_key:
            missing.append("GEMINI_API_KEY 沒填")
        if not self.allowed_guilds:
            missing.append("ALLOWED_GUILD_IDS 沒填，機器人在任何伺服器都不會回話")
        return missing
