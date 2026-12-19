import asyncio
import logging
import sys
from pathlib import Path

from dotenv import load_dotenv

HOME = Path(__file__).resolve().parent
sys.path.insert(0, str(HOME))
load_dotenv(HOME / ".env")

from pocha.app import PochaClient  # noqa: E402
from pocha.config import Config  # noqa: E402
from pocha.selftest import selftest  # noqa: E402


def main() -> None:
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
    config = Config.from_env(HOME)
    if "--selftest" in sys.argv[1:]:
        sys.exit(asyncio.run(selftest(config)))
    problems = config.problems()
    for problem in problems:
        logging.warning(problem)
    if not config.discord_token or not config.gemini_key:
        sys.exit("缺少必要設定，請照 README 填好 .env")
    PochaClient(config).run(config.discord_token, log_handler=None)


if __name__ == "__main__":
    main()
