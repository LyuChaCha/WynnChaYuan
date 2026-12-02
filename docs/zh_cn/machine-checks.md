# 簡中：機械檢查找到的問題

整理日期 2026-11-28。這份是拿程式對 zh_cn 語料跑十種「以前試過、真的抓得到錯」的比對，每一條都人工看過才放進來。

**2026-12-01 更新：第 3～8 類已由簡中團隊全部處理完畢**（佔位符順序 1 條、一名兩譯 8 組、撞名 10 組、任務名 3 組、名字翻了一半 1 條、問號候選 2 條；第 6 類的 Lost Soles 條已隨 quest-review 一併處理）。撞名與取名的取捨記在 [translation-decisions.md](translation-decisions.md)。第 1、2、9 類本來就是 0 條。

以下僅保留第 10 類的空白條目統計，留待簡中團隊安排補譯。

---

## 10. 簡中空白、繁中有譯文

同一句原文，繁中有譯文、簡中 dst 是空的，遊戲裡會顯示英文。只按檔案統計（2026-11-28 的 main）。

| 類別 | 檔案 | 條數 |
|---|---|---|
| 任務對話 | quest/（各任務檔合計） | 199 |
| 任務對話 | secret/（其中 the-royal-university's-library.json 141、wynn-plains-monument.json 21、ruins-of-detlas.json 20、shadowy-dealings.json 20） | 262 |
| 任務對話 | quest.json | 80 |
| 任務對話 | dialogue-choice.json | 35 |
| 名牌 | npc.json | 7,228 |
| 名牌 | label.json | 284 |
| 地點 | discovery-name.json（探索點名，307 條全空；繁中已改成翻譯，簡中要不要翻由團隊決定） | 307 |
| 介面 | quest-ui.json | 99 |
| 介面 | dungeon.json | 97 |
| 介面 | gui.json | 67 |
| 介面 | scoped/（幾乎都是 scoped/gear.json） | 58 |
| 介面 | raid.json、quest-name.json、lootrun.json、mini-quest.json、guild.json、wynntils.json | 14、11、4、4、2、2 |
| 物品名 | ingredient.json、material.json（不受「翻譯物品名稱」開關管，一律顯示） | 971、136 |
| 物品名 | gear-*.json、tome.json、aspect.json、charm.json（受開關管，預設關） | 6,283、160、128、5 |
| 其他 | misc.json | 3,890 |
| 其他 | cosmetics.json | 647 |
| 其他 | ability/、major-id.json、aspect-desc.json、ability-terms.json、discovery.json、unsorted.json | 56、35、14、6、6、3 |

玩家最常看到的是任務對話、名牌與探索點名；素材名（ingredient／material）不受開關影響，空著就一定是英文。
