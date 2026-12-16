# 發版要上傳的檔案

`gradle --no-daemon clean build --continue` 之後會有三顆 jar：

| 檔案 | Minecraft | 位置 |
|---|---|---|
| `wynnchayuan-fabric-<版本>+mc1.21.11.jar` | 1.21.11 | `fabric/build/libs/` |
| `wynnchayuan-neoforge-<版本>+mc1.21.11.jar` | 1.21.11 | `neoforge/build/libs/` |
| `wynnchayuan-fabric-<版本>+mc26.4.jar` | 26.4 | `fabric-26.4/build/libs/` |

GitHub release（tag `v<版本>`）上傳這次有發的那幾顆，檔名不要改：

1. `wynnchayuan-fabric-<版本>+mc1.21.11.jar`
2. `wynnchayuan-neoforge-<版本>+mc1.21.11.jar`
3. `wynnchayuan-fabric-<版本>+mc26.4.jar`

遊戲內更新會照玩家跑的 Minecraft 版本挑其中一顆，release 上的檔名要跟這裡一字不差。
下載回來還會對 jar 裡寫的 Minecraft 版本，放錯線的檔會被拒收。
（舊版找的是舊檔名：1.0.9 以前找 `wynnchayuan-<版本>.jar`，1.0.10、1.0.11 找沒標 Minecraft 版本的 `wynnchayuan-fabric-<版本>.jar`／`wynnchayuan-neoforge-<版本>.jar`。這些都不再提供，那些玩家按更新會失敗，要自己到 release 頁下載。）

```bash
v=<版本>
gh release create v$v --target <完整 SHA> --notes-file release.md \
  "fabric/build/libs/wynnchayuan-fabric-$v+mc1.21.11.jar" \
  "neoforge/build/libs/wynnchayuan-neoforge-$v+mc1.21.11.jar" \
  "fabric-26.4/build/libs/wynnchayuan-fabric-$v+mc26.4.jar"
```

只發其中一條線的話，指令裡只放那條線的檔。
發完用 `gh release view v$v --json assets --jq '.assets[].name'` 對一次，這次有發的名字都要在。
Modrinth／CurseForge 也是傳對應的檔案，26.4 那顆的遊戲版本標 26.4、另外兩顆標 1.21.11。

## version.json

模組照自己跑的那條線讀 `latestByMc`：

```json
"latest": "1.0.12",
"latestByMc": {
 "1.21.11": "1.0.12",
 "26.4": "1.0.12"
}
```

- 每條線填自己最新的版本；只發其中一條線時，另一條不要動。
- `latest` 是給只認得這個欄位的舊版讀的：1.0.11（含）以前的 1.21.11，以及 1.0.11 的 26.4（它照 `latest` 去下載 `+mc26.4` 那一顆）。所以 `latest` 只能填**兩條線都有發**的版本；只發一條線時 `latest` 不要動（舊版玩家這次收不到通知，但不會下載失敗）。1.0.10、1.0.11 的 1.21.11 看得到通知，但它們找的是沒標 Minecraft 版本的舊檔名，按更新會失敗。
- 還沒發過的線不要放進來，不然那條線的玩家會看到有新版卻下載不到。
- `mod_version` 要是其中一條線的值；`latest` 不能比任何一條線新；這幾個版本在 `notes` 都要有完整的更新說明。`tools/check-version.py` 會擋。
- 建置要 Gradle 9.9 以上、JDK 25 跑 Gradle（1.21.11 的兩個子專案用工具鏈自動找 JDK 21，機器上兩個都要裝）。
