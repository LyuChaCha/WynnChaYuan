import asyncio
import random
import tempfile
import unittest
from pathlib import Path

from pocha.chat import Wake, guess_intent, skip_reason
from pocha.config import DEFAULT_CASUAL_WAKE, DEFAULT_WAKE, _list
from pocha.core import CRASHES, DODGES, Message, Pocha
from pocha.gemini import GeminiError
from pocha.lore import Lore
from pocha.names import NameBook

CATS = ["quest", "mini", "raid", "dungeon", "lootrun", "discovery", "cave", "event", "altar", "trial",
        "npc", "mob", "ability", "item", "gear", "majorid", "aspect", "identification", "archetype", "term"]
QUEST, NPC, MOB, ABILITY, GEAR, MAJOR = 1 << 0, 1 << 10, 1 << 11, 1 << 12, 1 << 14, 1 << 15
GUARDIAN_DESC = ["Devout Union gains +20% damage redirection and +4 radius.", "Devout Union 的傷害轉移提高 +20%，半徑增加 +4。"]
ANGELS_DESC = ["Your Arrow Shield turns into 2 sentient bows that fire at nearby enemies.",
               "你的箭矢護盾將轉化為 2 把有自主意志的弓，向附近敵人射擊。"]
TABLES = {"zh_tw": {"cats": CATS, "rows": [
    [QUEST, "Arachnids' Ascent", "蛛群登巔", 3],
    [NPC, "Captain Enduyn", "Enduyn 隊長", 3],
    [QUEST, "Cowfusion", "莫名其牛", 3],
    [MOB, "Scarlet Megabat", "緋紅巨蝠", 3],
    [GEAR | MAJOR, "Guardian", "守護者", 3, GUARDIAN_DESC],
    [ABILITY, "Guardian Angels", "守護天使", 3, ANGELS_DESC],
    [MOB, "Door Guardian", "大門守護者", 3],
]}}
LORE = """# 第三章

## 3.4 失落者峽谷

### 峽谷巨像

峽谷巨像是 Dogun 族信奉的守護者（Guardian），沉睡在失落者峽谷深處。

## 易錯譯名

| 英文 | 譯名 | 備註 |
|---|---|---|
| Guardian | 守護者 | 峽谷巨像是 Dogun 的守護者 |
| Rune Guardians | 符文守護者 | 地城首領 |
"""
GUILD = 111
OTHER_GUILD = 999
EXAMPLE = "請問任務-蛛群登巔 要把補給送到Enduyn 隊長 但補給沒有了應該怎做"


class FakeGemini:
    def __init__(self):
        self.calls = []
        self.quota = False
        self.forget_glossary_once = False
        self.chat_replies = []
        self.chat_error = None

    async def intent(self, text):
        self.calls.append(("intent", text))
        if self.quota:
            raise GeminiError("quota")
        intent, term = guess_intent(text)
        if "處理一下" in text:
            intent = "translate"
        return intent, term

    async def translate(self, text, glossary, insist=None):
        self.calls.append(("translate", text, list(glossary), insist))
        if self.quota:
            raise GeminiError("quota")
        terms = dict(glossary)
        if text == EXAMPLE:
            quest = terms.get("蛛群登巔", "Spider Climb")
            captain = terms.get("Enduyn 隊長", "Captain Enduyn")
            if self.forget_glossary_once and not insist:
                quest = "Spider Peak"
            return {"lang": "zh", "zh_tw": "",
                    "en": f"For the quest {quest}, I need to bring supplies to {captain}, but I ran out. What should I do?"}
        if text.startswith("Where"):
            return {"lang": "en", "zh_tw": f"{terms.get('Scarlet Megabat', '紅色大蝙蝠')}在哪裡打？", "en": ""}
        return {"lang": "zh", "zh_tw": "", "en": f"EN<{text}>"}

    async def answer(self, question, passages, facts):
        self.calls.append(("answer", question, passages, facts))
        return "- Major ID：守護者（Guardian）讓 Devout Union 的傷害轉移提高。\n- 劇情：峽谷巨像是 Dogun 的守護者。"

    async def chat(self, history, text, facts, avoid=None, fresh=False):
        self.calls.append(("chat", history, text, facts, avoid, fresh))
        if self.chat_error:
            raise self.chat_error
        if self.chat_replies:
            return self.chat_replies.pop(0)
        return "可以 扁的就是綠茶"


class Never(random.Random):
    def random(self):
        return 0.99


class Always(random.Random):
    def random(self):
        return 0.0


def make(clock=None, rng=None):
    folder = Path(tempfile.mkdtemp())
    (folder / "03-canyon.md").write_text(LORE, encoding="utf-8")
    brain = FakeGemini()
    now = [1000.0]
    bot = Pocha(brain, names=lambda: NameBook(TABLES), lore=lambda lore=Lore.from_folder(folder): lore,
                wake=Wake(_list(DEFAULT_WAKE), _list(DEFAULT_CASUAL_WAKE)),
                allowed_guilds=frozenset({GUILD}), idle_seconds=1800, clock=clock or (lambda: now[0]),
                rng=rng or Never())
    return bot, brain, now


class Chat:
    def __init__(self, bot, guild=GUILD, channel=1):
        self.bot, self.guild, self.channel = bot, guild, channel
        self.log = []
        self.next_id = 1

    def say(self, content, author=7, name="芋圓", bot=False, mention=False, reply_to=None):
        msg = Message(self.next_id, self.channel, self.guild, author, name, bot, content, mention, reply_to)
        self.next_id += 1

        async def earlier():
            return list(reversed(self.log))

        replies = asyncio.run(self.bot.handle(msg, earlier))
        self.log.append(msg)
        return msg, replies


class TranslateMode(unittest.TestCase):
    def test_wake_translates_previous_message_with_names(self):
        bot, brain, _ = make()
        chat = Chat(bot)
        asked, _ = chat.say(EXAMPLE, author=1, name="小明")
        _, replies = chat.say("破茶幫忙翻譯處理一下", author=2)
        self.assertEqual(len(replies), 2)
        self.assertIn("開始翻", replies[0].text)
        embed = replies[1].embed
        self.assertEqual(replies[1].to, asked.id)
        self.assertIn("Arachnids' Ascent", embed["description"])
        self.assertIn("Captain Enduyn", embed["description"])
        names = embed["fields"][0]["value"]
        self.assertIn("**蛛群登巔** ↔ [Arachnids' Ascent]", names)
        self.assertIn("（任務）", names)
        self.assertIn("**Enduyn 隊長** ↔ Captain Enduyn（NPC）", names)
        glossary = [c for c in brain.calls if c[0] == "translate"][0][2]
        self.assertIn(("蛛群登巔", "Arachnids' Ascent"), glossary)

    def test_reply_target_wins(self):
        bot, _, _ = make()
        chat = Chat(bot)
        first, _ = chat.say(EXAMPLE, author=1)
        chat.say("今天天氣好好喔大家", author=3)
        _, replies = chat.say("破茶 翻譯這句", author=2, reply_to=first)
        self.assertEqual(replies[1].to, first.id)

    def test_new_messages_and_english_goes_to_chinese(self):
        bot, _, _ = make()
        chat = Chat(bot)
        chat.say("破茶幫忙翻譯處理一下", author=2)
        msg, replies = chat.say("Where do I farm Scarlet Megabat?", author=5, name="Steve")
        embed = replies[0].embed
        self.assertEqual(embed["description"], "緋紅巨蝠在哪裡打？")
        self.assertIn("English → 繁體中文", embed["footer"]["text"])
        self.assertIn("**Scarlet Megabat** ↔ 緋紅巨蝠（怪物）", embed["fields"][0]["value"])

    def test_skips_filler_and_links_and_bilingual(self):
        bot, brain, _ = make()
        chat = Chat(bot)
        chat.say("破茶幫忙翻譯處理一下", author=2)
        for text in ("哈哈", "哈哈哈哈", "ok", "lol", "https://example.com/x", "<:pog:123456>",
                     "這個任務 is really hard to finish 我卡很久了 help me please"):
            _, replies = chat.say(text)
            self.assertEqual(replies, [], text)
        self.assertEqual([c for c in brain.calls if c[0] == "translate"], [])

    def test_leave_then_silence(self):
        bot, brain, _ = make()
        chat = Chat(bot)
        chat.say("破茶幫忙翻譯處理一下", author=2)
        _, replies = chat.say("破茶滾蛋")
        self.assertIn("我閃", replies[0].text)
        before = len(brain.calls)
        _, replies = chat.say("這句話應該不會再被翻譯了吧")
        self.assertEqual(replies, [])
        self.assertEqual(len(brain.calls), before)

    def test_idle_timeout(self):
        bot, _, now = make()
        chat = Chat(bot)
        chat.say("破茶幫忙翻譯處理一下", author=2)
        now[0] += 1801
        gone = bot.sweep()
        self.assertEqual(gone[0][0], 1)
        self.assertEqual(chat.say("之後講的話都不用翻譯")[1], [])

    def test_retry_when_glossary_ignored(self):
        bot, brain, _ = make()
        brain.forget_glossary_once = True
        chat = Chat(bot)
        chat.say(EXAMPLE, author=1)
        _, replies = chat.say("破茶幫忙翻譯處理一下", author=2)
        self.assertIn("Arachnids' Ascent", replies[1].embed["description"])
        calls = [c for c in brain.calls if c[0] == "translate"]
        self.assertEqual(len(calls), 2)
        self.assertTrue(calls[1][3])

    def test_quota_says_once(self):
        bot, brain, _ = make()
        chat = Chat(bot)
        chat.say("破茶幫忙翻譯處理一下", author=2)
        brain.quota = True
        _, first = chat.say("第一句很長的中文訊息需要翻譯")
        _, second = chat.say("第二句很長的中文訊息需要翻譯")
        self.assertEqual(first[0].text, "現在翻不了，等一下再叫我。")
        self.assertEqual(second, [])


class WakeAndGuilds(unittest.TestCase):
    def test_other_guild_ignored(self):
        bot, brain, _ = make()
        chat = Chat(bot, guild=OTHER_GUILD)
        self.assertEqual(chat.say("破茶幫忙翻譯處理一下")[1], [])
        self.assertEqual(chat.say("破茶 你好", mention=True)[1], [])
        self.assertEqual(brain.calls, [])

    def test_green_tea_is_not_a_wake_word_mid_sentence(self):
        wake = Wake(_list(DEFAULT_WAKE), _list(DEFAULT_CASUAL_WAKE))
        for text in ("我喜歡喝綠茶", "今天買了綠茶拿鐵", "綠茶好喝", "綠茶味的冰淇淋"):
            self.assertFalse(wake.called(text, False), text)
        for text in ("綠茶 幫我翻譯", "綠茶，你在嗎", "欸綠茶，可以痛扁芋圓嗎", "可以嗎 綠茶", "LuCha 你好",
                     "lucha what is this", "胖呆", "嚕茶救我", "破茶滾蛋"):
            self.assertTrue(wake.called(text, False), text)
        self.assertFalse(wake.called("Lucharito is a word", False))
        self.assertTrue(wake.called("隨便一句話", True))

    def test_green_tea_drinker_not_woken(self):
        bot, brain, _ = make()
        chat = Chat(bot)
        self.assertEqual(chat.say("我喜歡喝綠茶")[1], [])
        self.assertEqual(brain.calls, [])


class AskAndChat(unittest.TestCase):
    def assert_major_id_first(self, embed):
        first = embed["fields"][0]
        self.assertTrue(first["name"].startswith("守護者 ↔ Guardian（Major ID"), first["name"])
        self.assertIn("Devout Union 的傷害轉移提高 +20%", first["value"])

    def test_guardian_question_puts_major_id_first(self):
        bot, brain, _ = make()
        _, replies = Chat(bot).say("胖呆 守護者是什麼")
        embed = replies[0].embed
        self.assertEqual(embed["title"], "守護者")
        self.assert_major_id_first(embed)
        self.assertIn("峽谷巨像", embed["description"])
        names = [f["name"] for f in embed["fields"]]
        self.assertTrue(any("大門守護者" in f["value"] for f in embed["fields"] if f["name"] == "其他同名或相近的")
                        or any("大門守護者" in n for n in names))
        self.assertIn("03-canyon.md", embed["fields"][-1]["value"])
        answer = [c for c in brain.calls if c[0] == "answer"][0]
        self.assertTrue(any("Dogun" in p for p in answer[2]))
        self.assertTrue(answer[3][0].startswith("守護者 = Guardian（majorid"))
        self.assertIn("Devout Union gains", answer[3][0])

    def test_major_id_hint_in_english(self):
        bot, _, _ = make()
        _, replies = Chat(bot).say("破茶 guardian major id")
        self.assertTrue(replies[0].embed["fields"][0]["name"].startswith("Guardian ↔ 守護者 (Major ID"))
        _, replies = Chat(bot).say("胖呆 守護者詞條是什麼")
        self.assert_major_id_first(replies[0].embed)

    def test_ability_question(self):
        bot, _, _ = make()
        _, replies = Chat(bot).say("破茶 Guardian Angels 是什麼")
        first = replies[0].embed["fields"][0]
        self.assertEqual(first["name"], "守護天使 ↔ Guardian Angels（技能）")
        self.assertIn("自主意志的弓", first["value"])
        _, replies = Chat(bot).say("LuCha what is Guardian Angels")
        first = replies[0].embed["fields"][0]
        self.assertTrue(first["name"].startswith("Guardian Angels ↔ 守護天使 (Ability"), first["name"])
        self.assertIn("sentient bows", first["value"])
        _, replies = Chat(bot).say("破茶 守護天使是什麼技能")
        first = replies[0].embed["fields"][0]
        self.assertTrue(first["name"].startswith("守護天使 ↔ Guardian Angels（技能"), first["name"])
        self.assertIn("自主意志的弓", first["value"])

    def test_name_question_answers_from_table(self):
        bot, _, _ = make()
        _, replies = Chat(bot).say("破茶 Enduyn 中文叫什麼")
        self.assertIn("Enduyn 隊長", replies[0].embed["fields"][0]["name"])
        _, replies = Chat(bot).say("破茶 蛛群登巔英文是哪個任務")
        first = replies[0].embed["fields"][0]
        self.assertIn("Arachnids' Ascent", first["name"])
        self.assertIn("wynncraft.wiki.gg", first["value"])

    def test_unknown_name_is_not_invented(self):
        bot, brain, _ = make()
        _, replies = Chat(bot).say("破茶 Zzyzx 中文叫什麼")
        self.assertIn("查不到", replies[0].text)
        self.assertEqual([c for c in brain.calls if c[0] in ("answer", "chat")], [])

    def test_banter(self):
        bot, brain, _ = make()
        chat = Chat(bot)
        chat.say("今天好累")
        _, replies = chat.say("LuCha 可以痛扁芋圓嗎", name="阿茶")
        self.assertEqual(replies[0].text, "可以 扁的就是綠茶")
        self.assertIsNone(replies[0].embed)
        call = [c for c in brain.calls if c[0] == "chat"][0]
        self.assertIn(("芋圓", "今天好累"), call[1])
        self.assertNotIn(1, bot.sessions)

    def test_keyword_fallback_when_gemini_down(self):
        bot, brain, _ = make()
        brain.quota = True
        _, replies = Chat(bot).say("破茶滾蛋")
        self.assertIn("沒在翻", replies[0].text)


class ChatContext(unittest.TestCase):
    def test_channel_conversation_is_context(self):
        bot, brain, _ = make()
        chat = Chat(bot)
        for i in range(20):
            chat.say(f"第{i}句閒聊", author=10 + i % 3, name=["芋圓", "小明", "阿茶"][i % 3])
        chat.say("破茶 你覺得呢", name="小明")
        history = [c for c in brain.calls if c[0] == "chat"][0][1]
        self.assertEqual(len(history), 15)
        self.assertEqual(history[-1], ("小明", "第19句閒聊"))
        self.assertEqual({who for who, _ in history}, {"芋圓", "小明", "阿茶"})
        chat.say("芋圓剛剛說什麼")
        _, replies = chat.say("胖呆 那你呢")
        second = [c for c in brain.calls if c[0] == "chat"][1]
        self.assertIn(("破茶", "可以 扁的就是綠茶"), second[1])
        self.assertEqual(second[4], ["可以 扁的就是綠茶"])

    def test_repeated_reply_is_rerolled(self):
        bot, brain, _ = make()
        chat = Chat(bot)
        brain.chat_replies = ["你先", "你先啦", "我只是一包茶葉"]
        chat.say("破茶 幫我")
        _, replies = chat.say("破茶 幫我啦")
        calls = [c for c in brain.calls if c[0] == "chat"]
        self.assertEqual(len(calls), 3)
        self.assertTrue(calls[2][5])
        self.assertEqual(replies[0].text, "我只是一包茶葉")
        self.assertEqual(list(bot.recent), ["你先", "我只是一包茶葉"])

    def test_different_reply_is_kept(self):
        bot, brain, _ = make()
        chat = Chat(bot)
        brain.chat_replies = ["你先", "晚餐吃土 我請"]
        chat.say("破茶 幫我")
        chat.say("破茶 晚餐吃什麼")
        self.assertEqual(len([c for c in brain.calls if c[0] == "chat"]), 2)

    def test_sometimes_only_reacts(self):
        bot, brain, _ = make(rng=Always())
        _, replies = Chat(bot).say("破茶你好可愛")
        self.assertIsNotNone(replies[0].reaction)
        self.assertIsNone(replies[0].text)
        self.assertEqual([c for c in brain.calls if c[0] == "chat"], [])
        bot, brain, _ = make(rng=Always())
        _, replies = Chat(bot).say("破茶 晚餐吃什麼")
        self.assertIsNone(replies[0].reaction)


class ChatFailures(unittest.TestCase):
    def test_blocked_gets_a_dodge_and_logs_reason(self):
        bot, brain, _ = make(rng=random.Random(3))
        brain.chat_error = GeminiError("blocked", "finishReason=SAFETY blocked=HARASSMENT", model="gemini-x")
        chat = Chat(bot)
        with self.assertLogs("pocha", "WARNING") as logs:
            seen = [chat.say("破茶 槍斃芋圓")[1][0].text for _ in range(6)]
        self.assertTrue(all(line in DODGES["zh"] for line in seen))
        self.assertTrue(all(a != b for a, b in zip(seen, seen[1:])))
        self.assertTrue(any("finishReason=SAFETY" in line and "model=gemini-x" in line for line in logs.output))

    def test_api_failure_gets_a_crash_line(self):
        bot, brain, _ = make()
        brain.chat_error = GeminiError("timeout", "40s", model="gemini-x")
        _, replies = Chat(bot).say("破茶 在嗎")
        self.assertIn(replies[0].text, CRASHES["zh"])


class Rules(unittest.TestCase):
    def test_skip_reasons(self):
        book = NameBook(TABLES)
        self.assertEqual(skip_reason("哈哈", []), "filler")
        self.assertEqual(skip_reason("ok", []), "filler")
        self.assertEqual(skip_reason("😂😂", []), "empty")
        self.assertIsNone(skip_reason(EXAMPLE, book.find(EXAMPLE)))
        self.assertIsNone(skip_reason("蛛群登巔", book.find("蛛群登巔")))


if __name__ == "__main__":
    unittest.main()
