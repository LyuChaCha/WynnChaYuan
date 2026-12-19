import asyncio
import json
import os
import unittest
from unittest import mock

from pocha import gemini as gemini_module
from pocha.gemini import CHAT_SYSTEM, CHAT_TEMPERATURE, SELF_NAME, STEADY_TEMPERATURE, Gemini, GeminiError, chat_turns

EXAMPLE = "請問任務-蛛群登巔 要把補給送到Enduyn 隊長 但補給沒有了應該怎做"


def ok(text, finish="STOP"):
    return 200, json.dumps({
        "candidates": [{"content": {"parts": [{"text": text}], "role": "model"}, "finishReason": finish, "index": 0}],
        "usageMetadata": {"promptTokenCount": 120, "candidatesTokenCount": 30, "totalTokenCount": 150},
        "modelVersion": "gemini-3.5-flash-lite",
        "responseId": "abc",
    })


class Scripted(Gemini):
    def __init__(self, *responses):
        super().__init__("test-key", "gemini-3.5-flash-lite")
        self.responses = list(responses)
        self.sent = []

    async def _post(self, url, body, headers):
        self.sent.append((url, body, headers))
        return self.responses.pop(0)


def run(coro):
    return asyncio.run(coro)


class Requests(unittest.TestCase):
    def test_translate_request_shape(self):
        bot = Scripted(ok('{"lang":"zh","zh_tw":"","en":"Bring supplies to Captain Enduyn for Arachnids\' Ascent."}'))
        out = run(bot.translate(EXAMPLE, [("蛛群登巔", "Arachnids' Ascent")]))
        self.assertEqual(out["lang"], "zh")
        url, body, headers = bot.sent[0]
        self.assertEqual(url, "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent")
        self.assertNotIn("key=", url)
        self.assertEqual(headers["x-goog-api-key"], "test-key")
        self.assertNotIn("@", headers["user-agent"])
        self.assertIn("parts", body["systemInstruction"])
        self.assertEqual(body["contents"][0]["role"], "user")
        self.assertIn("蛛群登巔 → Arachnids' Ascent", body["contents"][0]["parts"][0]["text"])
        config = body["generationConfig"]
        self.assertEqual(config["responseMimeType"], "application/json")
        self.assertEqual(config["responseSchema"]["required"], ["lang", "zh_tw", "en"])

    def test_intent_schema(self):
        bot = Scripted(ok('{"intent":"ask","term":"守護者"}'))
        self.assertEqual(run(bot.intent("守護者是什麼")), ("ask", "守護者"))
        enum = bot.sent[0][1]["generationConfig"]["responseSchema"]["properties"]["intent"]["enum"]
        self.assertEqual(enum, ["translate", "leave", "ask", "chat"])

    def test_chat_is_plain_text_multi_turn(self):
        bot = Scripted(ok("可以 扁的就是綠茶"))
        history = [("芋圓", "今天好累"), (SELF_NAME, "累就去睡"), ("小明", "哈哈")]
        self.assertEqual(run(bot.chat(history, "阿茶：可以痛扁芋圓嗎", [])), "可以 扁的就是綠茶")
        body = bot.sent[0][1]
        self.assertNotIn("responseMimeType", body["generationConfig"])
        self.assertEqual([c["role"] for c in body["contents"]], ["user", "model", "user"])
        self.assertEqual(body["contents"][2]["parts"][0]["text"], "小明：哈哈\n阿茶：可以痛扁芋圓嗎")

    def test_temperatures(self):
        bot = Scripted(ok("你先"), ok('{"lang":"en","zh_tw":"嗨","en":""}'), ok("答案"))
        run(bot.chat([], "芋圓：胖呆幫我", []))
        run(bot.translate("hi", []))
        run(bot.answer("問題", ["資料"], []))
        temps = [sent[1]["generationConfig"]["temperature"] for sent in bot.sent]
        self.assertEqual(temps, [CHAT_TEMPERATURE, STEADY_TEMPERATURE, STEADY_TEMPERATURE])
        self.assertGreaterEqual(CHAT_TEMPERATURE, 1.0)
        self.assertLessEqual(STEADY_TEMPERATURE, 0.3)

    def test_persona_has_examples(self):
        self.assertIn("可以 扁的就是綠茶", CHAT_SYSTEM)
        self.assertGreaterEqual(CHAT_SYSTEM.count(" → "), 5)
        self.assertIn("不要照抄", CHAT_SYSTEM)
        bot = Scripted(ok("你先"))
        run(bot.chat([], "芋圓：嗨", []))
        self.assertEqual(bot.sent[0][1]["systemInstruction"]["parts"][0]["text"], CHAT_SYSTEM)

    def test_drops_temperature_when_model_refuses(self):
        refused = (400, json.dumps({"error": {"code": 400, "status": "INVALID_ARGUMENT",
                                              "message": "temperature is not supported for this model"}}))
        bot = Scripted(refused, ok("你先"), ok("我只是一包茶葉"))
        self.assertEqual(run(bot.chat([], "芋圓：嗨", [])), "你先")
        self.assertNotIn("temperature", bot.sent[1][1]["generationConfig"])
        run(bot.chat([], "芋圓：你是什麼", []))
        self.assertNotIn("temperature", bot.sent[2][1]["generationConfig"])

    def test_turns_start_with_user(self):
        turns = chat_turns([(SELF_NAME, "嗨"), ("芋圓", "安安")], "阿茶：在嗎")
        self.assertEqual([t["role"] for t in turns], ["user"])

    def test_thought_parts_skipped(self):
        bot = Scripted((200, json.dumps({"candidates": [{"content": {"parts": [
            {"text": "thinking...", "thought": True}, {"text": "答案"}], "role": "model"}, "finishReason": "STOP"}]})))
        self.assertEqual(run(bot.answer("問題", ["資料"], [])), "答案")


class Failures(unittest.TestCase):
    def expect(self, kind, *responses):
        bot = Scripted(*responses)
        with self.assertRaises(GeminiError) as caught:
            run(bot.chat([], "嗨", []))
        self.assertEqual(caught.exception.kind, kind)
        return caught.exception, bot

    def test_prompt_blocked(self):
        self.expect("blocked", (200, json.dumps({"promptFeedback": {"blockReason": "SAFETY"}})))

    def test_no_candidates(self):
        self.expect("blocked", (200, json.dumps({"candidates": []})))

    def test_finish_safety(self):
        self.expect("blocked", (200, json.dumps({"candidates": [{"finishReason": "SAFETY", "index": 0}]})))

    def test_quota_reads_retry_delay(self):
        error, _ = self.expect("quota", (429, json.dumps({"error": {
            "code": 429, "message": "You exceeded your current quota.", "status": "RESOURCE_EXHAUSTED",
            "details": [{"@type": "type.googleapis.com/google.rpc.QuotaFailure", "violations": []},
                        {"@type": "type.googleapis.com/google.rpc.RetryInfo", "retryDelay": "37s"}]}})))
        self.assertEqual(error.retry_after, 37.0)

    def test_server_error_retried_once(self):
        with mock.patch.object(gemini_module.asyncio, "sleep", new=mock.AsyncMock()):
            bot = Scripted((503, '{"error":{"code":503,"status":"UNAVAILABLE"}}'), ok("好"))
            self.assertEqual(run(bot.chat([], "嗨", [])), "好")
            error, bot = self.expect("unavailable", (500, "{}"), (500, "{}"))
        self.assertEqual(len(bot.sent), 2)

    def test_bad_request(self):
        self.expect("failed", (400, json.dumps({"error": {"code": 400, "message": "bad", "status": "INVALID_ARGUMENT"}})))

    def test_timeout(self):
        class Slow(Scripted):
            async def _post(self, url, body, headers):
                raise asyncio.TimeoutError
        with self.assertRaises(GeminiError) as caught:
            run(Slow().chat([], "嗨", []))
        self.assertEqual(caught.exception.kind, "timeout")

    def test_bad_json_from_model(self):
        bot = Scripted(ok("not json"))
        with self.assertRaises(GeminiError):
            run(bot.intent("嗨"))


@unittest.skipUnless(os.getenv("GEMINI_API_KEY"), "沒有 GEMINI_API_KEY，跳過真的 API 呼叫")
class Live(unittest.TestCase):
    def test_example_sentence(self):
        gemini = Gemini(os.environ["GEMINI_API_KEY"], os.getenv("GEMINI_MODEL") or "gemini-3.5-flash-lite")
        out = run(gemini.translate(EXAMPLE, [("蛛群登巔", "Arachnids' Ascent"), ("Enduyn 隊長", "Captain Enduyn")]))
        print(out)
        self.assertIn("Arachnids", out["en"])
        self.assertIn("Enduyn", out["en"])


if __name__ == "__main__":
    unittest.main()
