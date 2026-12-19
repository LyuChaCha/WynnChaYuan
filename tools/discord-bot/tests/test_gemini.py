import asyncio
import json
import os
import unittest
from unittest import mock

from pocha import gemini as gemini_module
from pocha.gemini import (CHAT_SYSTEM, CHAT_TEMPERATURE, CONTEXT_CHARS, FRESH_TEMPERATURE, SELF_NAME,
                          STEADY_TEMPERATURE, Gemini, GeminiError, chat_turns)

EXAMPLE = "請問任務-蛛群登巔 要把補給送到Enduyn 隊長 但補給沒有了應該怎做"


def ok(text, finish="STOP"):
    return 200, json.dumps({
        "candidates": [{"content": {"parts": [{"text": text}], "role": "model"}, "finishReason": finish, "index": 0}],
        "usageMetadata": {"promptTokenCount": 120, "candidatesTokenCount": 30, "totalTokenCount": 150},
        "modelVersion": "gemini-3.5-flash-lite",
        "responseId": "abc",
    })


MAIN = "gemini-3.5-flash-lite"
CHAT = "gemini-3.8-flash"
OLD = "gemini-3.1-flash-lite"


def model_of(url):
    return url.rsplit("/", 1)[1].split(":")[0]


def quota():
    return 429, json.dumps({"error": {"code": 429, "status": "RESOURCE_EXHAUSTED", "message": "quota"}})


class Scripted(Gemini):
    def __init__(self, *responses, model=MAIN, chat_model=CHAT):
        self.now = 0.0
        super().__init__("test-key", model, chat_model, clock=lambda: self.now)
        self.responses = list(responses)
        self.sent = []
        self.timeouts = []

    async def _post(self, url, body, headers, timeout):
        self.sent.append((url, json.loads(json.dumps(body)), headers))
        self.timeouts.append(timeout)
        response = self.responses.pop(0)
        if response == "timeout":
            self.now += timeout
            raise asyncio.TimeoutError
        return response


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

    def test_models_split(self):
        bot = Scripted(ok("你先"), ok('{"lang":"en","zh_tw":"嗨","en":""}'), ok("答案"), ok('{"intent":"chat","term":""}'))
        run(bot.chat([], "芋圓：胖呆幫我", []))
        run(bot.translate("hi", []))
        run(bot.answer("問題", ["資料"], []))
        run(bot.intent("嗨"))
        self.assertEqual([model_of(s[0]) for s in bot.sent], [CHAT, MAIN, MAIN, MAIN])

    def test_chat_falls_back_to_main_model_on_quota(self):
        bot = Scripted(quota(), ok("你先"))
        self.assertEqual(run(bot.chat([], "芋圓：嗨", [])), "你先")
        self.assertEqual([model_of(s[0]) for s in bot.sent], [CHAT, MAIN])
        bot = Scripted(quota(), quota())
        with self.assertRaises(GeminiError) as caught:
            run(bot.chat([], "芋圓：嗨", []))
        self.assertEqual(caught.exception.kind, "quota")

    def test_temperatures(self):
        bot = Scripted(ok("你先"), ok("你先啦"), ok('{"lang":"en","zh_tw":"嗨","en":""}'), ok("答案"),
                       model=OLD, chat_model=OLD)
        run(bot.chat([], "芋圓：胖呆幫我", []))
        run(bot.chat([], "芋圓：胖呆幫我", [], fresh=True))
        run(bot.translate("hi", []))
        run(bot.answer("問題", ["資料"], []))
        temps = [sent[1]["generationConfig"]["temperature"] for sent in bot.sent]
        self.assertEqual(temps, [CHAT_TEMPERATURE, FRESH_TEMPERATURE, STEADY_TEMPERATURE, STEADY_TEMPERATURE])
        self.assertLessEqual(STEADY_TEMPERATURE, 0.3)

    def test_newer_models_get_no_temperature(self):
        bot = Scripted(ok("你先"), ok('{"lang":"en","zh_tw":"嗨","en":""}'))
        run(bot.chat([], "芋圓：嗨", []))
        run(bot.translate("hi", []))
        for sent in bot.sent:
            self.assertNotIn("temperature", sent[1]["generationConfig"])

    def test_context_and_avoid_list(self):
        long = "很長" * 200
        history = [("芋圓", "剛剛那隻王好難"), ("小明", long), (SELF_NAME, "你先")]
        bot = Scripted(ok("我只是一包茶葉"))
        run(bot.chat(history, "阿茶：破茶你覺得呢", [], avoid=["你先", "吃土 我請"]))
        contents = bot.sent[0][1]["contents"]
        self.assertEqual([c["role"] for c in contents], ["user", "model", "user"])
        first = contents[0]["parts"][0]["text"].split("\n")
        self.assertEqual(first[0], "芋圓：剛剛那隻王好難")
        self.assertEqual(len(first[1]), len("小明：") + CONTEXT_CHARS)
        last = contents[2]["parts"][0]["text"]
        self.assertTrue(last.startswith("阿茶：破茶你覺得呢"))
        self.assertIn("你先 ／ 吃土 我請", last)

    def test_persona_has_examples(self):
        self.assertIn("可以 扁的就是綠茶", CHAT_SYSTEM)
        self.assertGreaterEqual(CHAT_SYSTEM.count(" → "), 5)
        self.assertIn("不准照抄", CHAT_SYSTEM)
        bot = Scripted(ok("你先"))
        run(bot.chat([], "芋圓：嗨", []))
        self.assertEqual(bot.sent[0][1]["systemInstruction"]["parts"][0]["text"], CHAT_SYSTEM)

    def test_drops_temperature_when_model_refuses(self):
        refused = (400, json.dumps({"error": {"code": 400, "status": "INVALID_ARGUMENT",
                                              "message": "temperature is not supported for this model"}}))
        bot = Scripted(refused, ok("你先"), ok("我只是一包茶葉"), model=OLD, chat_model=OLD)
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


class ChatFallback(unittest.TestCase):
    def test_unknown_chat_model_falls_back_for_good(self):
        missing = (404, json.dumps({"error": {"code": 404, "status": "NOT_FOUND", "message": "models/x is not found"}}))
        bot = Scripted(missing, ok("你先"), ok("不要"))
        with self.assertLogs("pocha.gemini", "WARNING") as logs:
            self.assertEqual(run(bot.chat([], "芋圓：嗨", [])), "你先")
        self.assertTrue(any("閒聊模型" in line and MAIN in line for line in logs.output))
        self.assertTrue(any("HTTP 404" in line for line in logs.output))
        run(bot.chat([], "芋圓：嗨", []))
        self.assertEqual([model_of(s[0]) for s in bot.sent], [CHAT, MAIN, MAIN])

    def test_bad_request_falls_back(self):
        bad = (400, json.dumps({"error": {"code": 400, "status": "INVALID_ARGUMENT", "message": "Invalid value"}}))
        bot = Scripted(bad, ok("你先"))
        self.assertEqual(run(bot.chat([], "芋圓：嗨", [])), "你先")
        self.assertEqual(bot.chat_model, MAIN)

    def test_timeout_falls_back_within_budget(self):
        bot = Scripted("timeout", ok("你先"))
        self.assertEqual(run(bot.chat([], "芋圓：槍斃芋圓", [])), "你先")
        self.assertEqual([model_of(s[0]) for s in bot.sent], [CHAT, MAIN])
        self.assertLessEqual(bot.timeouts[0], 26)
        self.assertLessEqual(sum(bot.timeouts), 40 + 1)
        self.assertEqual(bot.chat_model, CHAT)

    def test_three_timeouts_switch_model(self):
        bot = Scripted("timeout", ok("a"), "timeout", ok("b"), "timeout", ok("c"), ok("d"))
        for _ in range(3):
            run(bot.chat([], "芋圓：嗨", []))
        self.assertEqual(bot.chat_model, MAIN)
        run(bot.chat([], "芋圓：嗨", []))
        self.assertEqual(model_of(bot.sent[-1][0]), MAIN)

    def test_both_time_out(self):
        bot = Scripted("timeout", "timeout")
        with self.assertRaises(GeminiError) as caught:
            run(bot.chat([], "芋圓：嗨", []))
        self.assertEqual(caught.exception.kind, "timeout")

    def test_blocked_does_not_fall_back(self):
        bot = Scripted((200, json.dumps({"promptFeedback": {"blockReason": "SAFETY"}})))
        with self.assertRaises(GeminiError) as caught:
            run(bot.chat([], "芋圓：嗨", []))
        self.assertEqual(caught.exception.kind, "blocked")
        self.assertEqual(len(bot.sent), 1)


class QuotaPause(unittest.TestCase):
    def test_quota_pauses_chat_model_then_recovers(self):
        limited = (429, json.dumps({"error": {"code": 429, "status": "RESOURCE_EXHAUSTED", "message": "quota",
            "details": [{"@type": "type.googleapis.com/google.rpc.RetryInfo", "retryDelay": "120s"}]}}))
        bot = Scripted(limited, ok("a"), ok("b"), ok("c"))
        with self.assertLogs("pocha.gemini", "WARNING") as logs:
            run(bot.chat([], "芋圓：嗨", []))
            run(bot.chat([], "芋圓：嗨", []))
            bot.now += 121
            run(bot.chat([], "芋圓：嗨", []))
        self.assertEqual([model_of(s[0]) for s in bot.sent], [CHAT, MAIN, MAIN, CHAT])
        self.assertTrue(any("額度用完" in line for line in logs.output))
        self.assertTrue(any("恢復使用" in line for line in logs.output))

    def test_quota_without_retry_info_waits_an_hour(self):
        bot = Scripted(quota(), ok("a"))
        run(bot.chat([], "芋圓：嗨", []))
        self.assertEqual(bot.chat_paused_until, 3600)

    def test_daily_quota_waits_for_pacific_midnight(self):
        daily = (429, json.dumps({"error": {"code": 429, "status": "RESOURCE_EXHAUSTED", "message": "quota",
            "details": [{"@type": "type.googleapis.com/google.rpc.QuotaFailure", "violations": [
                {"quotaId": "GenerateRequestsPerDayPerProjectPerModel-FreeTier"}]}]}}))
        bot = Scripted(daily, ok("a"))
        with mock.patch.object(gemini_module, "seconds_to_daily_reset", return_value=5000.0):
            run(bot.chat([], "芋圓：嗨", []))
        self.assertEqual(bot.chat_paused_until, 5000.0)

    def test_seconds_to_reset(self):
        from datetime import datetime, timedelta, timezone
        now = datetime(2026, 12, 19, 23, 0, tzinfo=timezone(timedelta(hours=-8)))
        self.assertEqual(gemini_module.seconds_to_daily_reset(now), 3600 + gemini_module.RESET_MARGIN)


class Settings(unittest.TestCase):
    def test_chat_sends_relaxed_safety(self):
        bot = Scripted(ok("你先"), ok('{"lang":"en","zh_tw":"嗨","en":""}'))
        run(bot.chat([], "芋圓：槍斃芋圓", []))
        run(bot.translate("hi", []))
        safety = bot.sent[0][1]["safetySettings"]
        self.assertEqual({s["category"] for s in safety}, {
            "HARM_CATEGORY_HARASSMENT", "HARM_CATEGORY_HATE_SPEECH",
            "HARM_CATEGORY_DANGEROUS_CONTENT", "HARM_CATEGORY_SEXUALLY_EXPLICIT"})
        self.assertEqual({s["threshold"] for s in safety}, {"BLOCK_ONLY_HIGH"})
        self.assertNotIn("safetySettings", bot.sent[1][1])

    def test_thinking_and_timeouts(self):
        bot = Scripted(ok("你先"), ok('{"lang":"en","zh_tw":"嗨","en":""}'), ok("答案"))
        run(bot.chat([], "芋圓：嗨", []))
        run(bot.translate("hi", []))
        run(bot.answer("問題", ["資料"], []))
        levels = [s[1]["generationConfig"].get("thinkingConfig", {}).get("thinkingLevel") for s in bot.sent]
        self.assertEqual(levels, ["LOW", "MINIMAL", "LOW"])
        self.assertLessEqual(bot.timeouts[1], 20)
        self.assertGreater(bot.timeouts[2], 30)
        old = Scripted(ok("你先"), model="gemini-2.5-flash-lite", chat_model="gemini-2.5-flash-lite")
        run(old.chat([], "芋圓：嗨", []))
        self.assertNotIn("thinkingConfig", old.sent[0][1]["generationConfig"])

    def test_refused_setting_is_dropped(self):
        refused = (400, json.dumps({"error": {"code": 400, "message": "thinking level is not supported"}}))
        bot = Scripted(refused, ok("嗨"), ok("嗨"), chat_model=MAIN)
        run(bot.chat([], "芋圓：嗨", []))
        self.assertNotIn("thinkingConfig", bot.sent[1][1]["generationConfig"])
        run(bot.chat([], "芋圓：嗨", []))
        self.assertNotIn("thinkingConfig", bot.sent[2][1]["generationConfig"])


class Failures(unittest.TestCase):
    def expect(self, kind, *responses):
        bot = Scripted(*responses, chat_model=MAIN)
        with self.assertRaises(GeminiError) as caught:
            run(bot.chat([], "嗨", []))
        self.assertEqual(caught.exception.kind, kind)
        return caught.exception, bot

    def test_prompt_blocked(self):
        self.expect("blocked", (200, json.dumps({"promptFeedback": {"blockReason": "SAFETY"}})))

    def test_no_candidates(self):
        self.expect("empty", (200, json.dumps({"candidates": []})))

    def test_finish_safety(self):
        error, _ = self.expect("blocked", (200, json.dumps({"candidates": [{"finishReason": "SAFETY", "index": 0,
            "safetyRatings": [{"category": "HARM_CATEGORY_HARASSMENT", "probability": "HIGH", "blocked": True},
                              {"category": "HARM_CATEGORY_HATE_SPEECH", "probability": "NEGLIGIBLE"}]}]})))
        line = error.describe()
        self.assertIn("finishReason=SAFETY", line)
        self.assertIn("blocked=HARASSMENT", line)
        self.assertIn(f"model={MAIN}", line)
        self.assertNotIn("test-key", line)

    def test_empty_reply(self):
        self.expect("empty", (200, json.dumps({"candidates": [{"content": {"parts": []}, "finishReason": "MAX_TOKENS"}]})))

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
            async def _post(self, url, body, headers, timeout):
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
