# 破茶（Discord 機器人）

常駐在 Discord 的小幫手，用 Gemini 處理語言、用 WynnChaYuan 的語料查名稱：

- **翻譯模式**：叫「破茶幫忙翻譯一下」就開始翻這個頻道。先翻你回覆的那則（沒回覆就翻你前面別人講的那則），之後每則新訊息都翻：中文翻英文、英文翻繁中、其他語言兩種都給。訊息裡的遊戲名稱一律照語料的譯名，下面會列「譯名 ↔ 英文（類別）」。叫「破茶滾蛋」就停，30 分鐘沒人講話也會自己停。
- **查資料**：「胖呆 守護者是什麼」「破茶 guardian major id」「破茶 Enduyn 中文叫什麼」「LuCha who is Bob」。先查名稱表（任務、地點、NPC、怪物、物品、裝備，以及 Major ID、技能、意象、屬性詞條、流派、技能術語；Major ID／技能／意象附語料裡的效果說明），同一個詞有好幾個意思就全列，遊戲機制排最前面；劇情問題再拿 repo 的 `docs/lore/` 劇情摘要。這些資料交給 Gemini 整理，只照資料回答；查不到就說查不到。問題裡帶「詞條」「技能」「意象」「怪物」這類字會優先找那一類。
- **閒聊**：叫它但不是上面兩種，就跟你打屁（白爛模式，查資料與翻譯不會）。
- 不翻的訊息：純表情、純連結、「哈哈」「ok」這種、很短的、本來就中英夾雜的。

喚醒名：破茶、胖呆、嚕茶、綠茶、魯茶、盧茶、LuCha、LyuCha，或直接 @ 它。「綠茶」是日常詞，只有放在句首或句尾、而且旁邊是標點或空白時才算叫它（「綠茶，在嗎」「欸綠茶 幫我翻譯」「可以嗎 綠茶」會叫到；「我喜歡喝綠茶」「綠茶好喝」不會）。

只在 `.env` 的 `ALLOWED_GUILD_IDS` 列出的伺服器回話；其他伺服器的訊息完全不理，也不會送去 Gemini。

## 一、Discord 開發者後台

1. 到 https://discord.com/developers/applications 。可以沿用網站機器人的那個應用程式（網站用的 Interactions Endpoint 跟這支的 Gateway 連線可以並存），也可以另開一個新的應用程式，兩種都行。
2. 左邊 **Bot**：
   - 打開 **Message Content Intent**（不開的話讀不到訊息內容）。
   - **Reset Token** 拿到 token，只貼進主機上的 `.env`，不要傳給任何人。
3. 左邊 **OAuth2 → URL Generator**：Scopes 勾 `bot`；Bot Permissions 勾
   - View Channels（檢視頻道）
   - Read Message History（讀取訊息歷史）
   - Send Messages（傳送訊息）
   - Embed Links（嵌入連結）
   - Add Reactions（新增反應；閒聊偶爾只回一個表情）

   用產生的網址把機器人邀進你們的伺服器。若沿用網站機器人的應用程式，也要用這個新網址再邀一次（舊的邀請沒有這些權限）。

## 二、Gemini 金鑰

1. 到 https://aistudio.google.com/apikey ，用 Google 帳號登入，按 **Create API key**。
2. 金鑰貼進 `.env` 的 `GEMINI_API_KEY`。
3. 模型分兩個，都有免費額度：
   - `GEMINI_MODEL`：翻譯、判斷意圖、查資料，預設 `gemini-3.5-flash-lite`（快、便宜、穩定）。
   - `GEMINI_CHAT_MODEL`：閒聊，預設 `gemini-3.8-flash`，較聰明但可能較慢。想要穩、快就改成 `gemini-3.5-flash-lite`。
   - 閒聊模型額度用完（429）時改用 `GEMINI_MODEL`，照 Google 給的等待時間暫停（沒給就 1 小時；每日額度用完就停到太平洋時間午夜重置後，約台灣時間下午 4 點），時間到自動切回來。
   - 逾時（約 25 秒）或模型代碼不能用（400／404）時，那一句改用 `GEMINI_MODEL` 再送一次；連續逾時 3 次或模型不能用，這次執行就一直用 `GEMINI_MODEL`。切換與恢復主控台都會寫一行。
   - 要換就在 `.env` 填模型代碼，例如 `gemini-3.1-flash-lite`、`gemini-3.6-flash`；可用的代碼與哪些有免費額度看 https://aistudio.google.com/docs/pricing 。改完重開機器人。
   - Google 文件寫 3.5 以後的模型會忽略 temperature，所以閒聊的「隨機程度」只在 `gemini-3.1-flash-lite` 這類舊一點的模型有作用；新模型靠人設與防重複提示。
   機器人呼叫的是 `https://generativelanguage.googleapis.com/v1beta/models/<模型>:generateContent`，金鑰放在 `x-goog-api-key` 標頭。
4. 免費方案的內容 Google 會拿去改進產品；額度用完時機器人會回「現在翻不了，等一下再叫我」。

## 三、伺服器 ID

Discord 使用者設定 → 進階 → 打開 **開發者模式**；在伺服器圖示上按右鍵 → **複製伺服器 ID**。多個用逗號分隔，填進 `ALLOWED_GUILD_IDS`。

## 四、放上主機（Pterodactyl 的 Python 主機）

1. 把整個資料夾的檔案上傳到主機根目錄（`main.py` 要在最上層）。
2. 把 `.env.example` 複製一份改名成 `.env`（跟 `main.py` 同一層），填好 `DISCORD_TOKEN`、`GEMINI_API_KEY`、`ALLOWED_GUILD_IDS`。
3. 面板的 **Startup** 分頁：
   - **App py file**（或 PY_FILE）：`main.py`
   - **Requirements file**：`requirements.txt`
   - 其他維持預設。Python 版本 3.10 以上都可以。
4. 按 Start。主控台出現「登入為 …」就成功了。

第一次啟動會從 GitHub 抓名稱表（`translate-index` 分支的 `names-*.json`）與劇情摘要，存在 `data/` 裡，之後每天更新一次；抓不到時沿用 `data/` 裡現有的那份（打包好的 zip 已附一份名稱表）。

## 自我檢查

機器人回「腦袋當機」或一直沒反應時，在主機的主控台（或面板把啟動檔暫時改成 `main.py --selftest`）執行：

```
python main.py --selftest
```

它會用 `.env` 的金鑰，對 `GEMINI_MODEL` 和 `GEMINI_CHAT_MODEL` 各送一次最小請求和一次閒聊設定的請求，印出 HTTP 狀態、耗時與錯誤訊息前 200 字，然後結束。不會印出金鑰，結果可以直接貼給我們。

主控台裡「閒聊 … 花了 N ms」是每次閒聊的耗時；「閒聊失敗：…」那行會寫模型、HTTP 狀態、擋下的原因（blockReason／finishReason／被擋的類別）。

頻道沒權限時主控台會寫一次「頻道 X 沒有權限：需要檢視頻道／傳送訊息／讀取訊息歷史」，到 Discord 把那個頻道的這三個權限開給機器人就好。

## 五、`.env` 可以設的東西

見 `.env.example`。`WAKE_NAMES` 改喚醒名、`CASUAL_WAKE_NAMES` 指定哪些是日常詞、`IDLE_MINUTES` 改自動停的分鐘數。

## 六、隱私

- 只有叫它的那則訊息會送 Gemini 判斷意圖；翻譯模式開著時，那個頻道的新訊息會送 Google Gemini 翻譯。
- 閒聊會帶同頻道最近 15 則訊息（每則截短）與它自己最近 10 則回覆當上下文，只放在記憶體，重開就沒了。
- 機器人不存任何訊息；對外連線只用通用的 User-Agent。

## 七、測試

```
python -m unittest discover -s tests -t .
```

有設 `GEMINI_API_KEY` 環境變數時，會多跑一次真的 API 呼叫。
