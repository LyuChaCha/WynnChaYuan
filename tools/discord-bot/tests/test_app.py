import asyncio
import tempfile
import unittest
from pathlib import Path
from unittest import mock

import discord

from pocha.app import PochaClient
from pocha.config import Config


def forbidden():
    return discord.Forbidden(mock.Mock(status=403, reason="Forbidden"), {"code": 50001, "message": "Missing Access"})


class Channel:
    id = 42
    name = "閒聊"

    def typing(self):
        class Indicator:
            async def __aenter__(self):
                raise forbidden()

            async def __aexit__(self, *exc):
                return False
        return Indicator()


class Permissions(unittest.TestCase):
    def setUp(self):
        with mock.patch.dict("os.environ", {"DISCORD_TOKEN": "x", "GEMINI_API_KEY": "y", "ALLOWED_GUILD_IDS": "1"}):
            self.client = PochaClient(Config.from_env(Path(tempfile.mkdtemp())))

    def test_typing_without_access_is_skipped(self):
        async def go():
            ran = False
            async with self.client._typing(Channel()):
                ran = True
            return ran
        self.assertTrue(asyncio.run(go()))

    def test_no_access_warned_once(self):
        with self.assertLogs("pocha.app", "WARNING") as logs:
            self.client._no_access(Channel(), forbidden())
            self.client._no_access(Channel(), forbidden())
        self.assertEqual(len(logs.output), 1)
        self.assertIn("頻道 閒聊 沒有權限", logs.output[0])


if __name__ == "__main__":
    unittest.main()
