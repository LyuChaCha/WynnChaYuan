import asyncio
import os
import unittest

from pocha.gemini import Gemini

EXAMPLE = "請問任務-蛛群登巔 要把補給送到Enduyn 隊長 但補給沒有了應該怎做"


class Parsing(unittest.TestCase):
    def test_text_from_steps(self):
        data = {"id": "x", "status": "completed", "steps": [
            {"type": "thought", "content": []},
            {"type": "model_output", "content": [{"type": "text", "text": "{\"lang\":\"zh\"}"}]},
        ]}
        self.assertEqual(Gemini._last_text(data), "{\"lang\":\"zh\"}")

    def test_no_text(self):
        self.assertEqual(Gemini._last_text({"status": "failed", "steps": []}), "")


@unittest.skipUnless(os.getenv("GEMINI_API_KEY"), "沒有 GEMINI_API_KEY，跳過真的 API 呼叫")
class Live(unittest.TestCase):
    def test_example_sentence(self):
        gemini = Gemini(os.environ["GEMINI_API_KEY"], os.getenv("GEMINI_MODEL") or "gemini-3.5-flash-lite")
        out = asyncio.run(gemini.translate(EXAMPLE, [("蛛群登巔", "Arachnids' Ascent"), ("Enduyn 隊長", "Captain Enduyn")]))
        print(out)
        self.assertIn("Arachnids", out["en"])
        self.assertIn("Enduyn", out["en"])


if __name__ == "__main__":
    unittest.main()
