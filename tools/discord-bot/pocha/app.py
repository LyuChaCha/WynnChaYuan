from __future__ import annotations

import asyncio
import contextlib
import logging

import discord

from .chat import Wake
from .config import Config
from .core import Message, Pocha, Reply
from .gemini import Gemini
from .lore import LoreStore
from .store import NameStore

log = logging.getLogger("pocha.app")

QUIET = discord.AllowedMentions(everyone=False, users=False, roles=False, replied_user=False)
EARLIER_LIMIT = 15
NEEDED = "需要檢視頻道／傳送訊息／讀取訊息歷史"


class PochaClient(discord.Client):
    def __init__(self, config: Config):
        intents = discord.Intents.none()
        intents.guilds = True
        intents.guild_messages = True
        intents.message_content = True
        super().__init__(intents=intents, allowed_mentions=QUIET)
        self.config = config
        self.warned_channels: set[int] = set()
        self.names = NameStore(config.names_url, config.data_dir / "names")
        self.lore = LoreStore(config.data_dir / "lore", config.lore_dir)
        self.pocha = Pocha(
            brain=Gemini(config.gemini_key, config.gemini_model, config.gemini_chat_model),
            names=lambda: self.names.book,
            lore=lambda: self.lore.lore,
            wake=Wake(config.wake_names, config.casual_wake_names),
            allowed_guilds=config.allowed_guilds,
            idle_seconds=config.idle_minutes * 60,
        )

    async def setup_hook(self) -> None:
        self.names.load_cached()
        self.lore.load_cached()
        self.loop.create_task(self._refresh_loop())
        self.loop.create_task(self._sweep_loop())

    async def on_ready(self) -> None:
        log.info("登入為 %s，允許的伺服器：%s，模型：%s，閒聊模型：%s", self.user, sorted(self.config.allowed_guilds),
                 self.config.gemini_model, self.config.gemini_chat_model)

    async def _refresh_loop(self) -> None:
        while not self.is_closed():
            try:
                await self.names.refresh()
                await self.lore.refresh()
            except Exception:
                log.exception("更新名稱表或劇情資料失敗")
            await asyncio.sleep(24 * 3600)

    async def _sweep_loop(self) -> None:
        await self.wait_until_ready()
        while not self.is_closed():
            await asyncio.sleep(60)
            for channel_id, text in self.pocha.sweep():
                channel = self.get_channel(channel_id)
                if channel is not None:
                    try:
                        await channel.send(text)
                    except discord.Forbidden as error:
                        self._no_access(channel, error)
                    except discord.HTTPException as error:
                        log.warning("自動離開的通知送不出去：%s", error)

    def _no_access(self, channel, error: Exception | None = None) -> None:
        if channel.id in self.warned_channels:
            return
        self.warned_channels.add(channel.id)
        log.warning("頻道 %s 沒有權限：%s%s", getattr(channel, "name", channel.id), NEEDED, f"（{error}）" if error else "")

    def _can_talk(self, channel) -> bool:
        me = channel.guild.me if getattr(channel, "guild", None) else None
        if me is None:
            return True
        allowed = channel.permissions_for(me)
        thread = isinstance(channel, discord.Thread)
        can_send = allowed.send_messages_in_threads if thread else allowed.send_messages
        return allowed.view_channel and allowed.read_message_history and can_send

    @contextlib.asynccontextmanager
    async def _typing(self, channel):
        indicator = channel.typing()
        try:
            await indicator.__aenter__()
        except discord.HTTPException as error:
            log.debug("顯示正在輸入失敗：%s", error)
            yield
            return
        try:
            yield
        finally:
            with contextlib.suppress(discord.HTTPException):
                await indicator.__aexit__(None, None, None)

    def _wrap(self, message: discord.Message, reply_to: Message | None = None) -> Message:
        return Message(
            id=message.id,
            channel_id=message.channel.id,
            guild_id=message.guild.id if message.guild else None,
            author_id=message.author.id,
            author_name=message.author.display_name,
            is_bot=message.author.bot or message.webhook_id is not None,
            content=message.content or "",
            mentions_me=self.user is not None and self.user in message.mentions,
            reply_to=reply_to,
        )

    async def _replied(self, message: discord.Message) -> discord.Message | None:
        ref = message.reference
        if ref is None or ref.message_id is None:
            return None
        if isinstance(ref.resolved, discord.Message):
            return ref.resolved
        try:
            return await message.channel.fetch_message(ref.message_id)
        except discord.HTTPException:
            return None

    async def on_message(self, message: discord.Message) -> None:
        if message.author == self.user or message.guild is None:
            return
        if message.guild.id not in self.config.allowed_guilds:
            return
        woken = self.pocha.wake.called(message.content or "", self.user is not None and self.user in message.mentions)
        if (woken or message.channel.id in self.pocha.sessions) and not self._can_talk(message.channel):
            self._no_access(message.channel)
            return
        known = {message.id: message}
        replied = None
        if woken:
            original = await self._replied(message)
            if original is not None:
                known[original.id] = original
                replied = self._wrap(original)

        async def earlier() -> list[Message]:
            found = []
            try:
                async for older in message.channel.history(limit=EARLIER_LIMIT, before=message):
                    known[older.id] = older
                    found.append(self._wrap(older))
            except discord.Forbidden as error:
                self._no_access(message.channel, error)
            except discord.HTTPException as error:
                log.warning("讀不到前面的訊息：%s", error)
            return found

        msg = self._wrap(message, replied)
        if woken or message.channel.id in self.pocha.sessions:
            async with self._typing(message.channel):
                replies = await self.pocha.handle(msg, earlier)
        else:
            replies = await self.pocha.handle(msg, earlier)
        for reply in replies:
            await self._send(known.get(reply.to, message), reply)

    async def _send(self, target: discord.Message, reply: Reply) -> None:
        if reply.reaction:
            try:
                await target.add_reaction(reply.reaction)
            except discord.Forbidden:
                log.debug("頻道 %s 不能加反應", getattr(target.channel, "name", target.channel.id))
            except discord.HTTPException as error:
                log.warning("加不了反應：%s", error)
            return
        embed = discord.Embed.from_dict(reply.embed) if reply.embed else None
        try:
            await target.reply(content=reply.text, embed=embed, mention_author=False, allowed_mentions=QUIET)
        except discord.Forbidden as error:
            self._no_access(target.channel, error)
        except discord.HTTPException as error:
            log.warning("回覆送不出去：%s", error)
