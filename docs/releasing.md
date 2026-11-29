# 發版要上傳的檔案

`gradle --no-daemon clean build --continue` 之後會有兩顆 jar：

| 檔案 | 位置 |
|---|---|
| `wynnchayuan-fabric-<版本>.jar` | `fabric/build/libs/` |
| `wynnchayuan-neoforge-<版本>.jar` | `neoforge/build/libs/` |

GitHub release（tag `v<版本>`）要上傳**三顆**：

1. `wynnchayuan-fabric-<版本>.jar`
2. `wynnchayuan-neoforge-<版本>.jar`
3. `wynnchayuan-<版本>.jar`：Fabric 那顆的複本，只改檔名

第 3 顆不能省：1.0.9 以前的遊戲內更新寫死下載 `v<版本>/wynnchayuan-<版本>.jar`，少了它舊版玩家按「直接更新」會失敗。
新版的遊戲內更新下載的是第 1、2 顆，release 上的檔名要跟這裡一字不差。

```bash
v=<版本>
cp fabric/build/libs/wynnchayuan-fabric-$v.jar "$TMP/wynnchayuan-$v.jar"
gh release create v$v --target <完整 SHA> --notes-file release.md \
  fabric/build/libs/wynnchayuan-fabric-$v.jar \
  neoforge/build/libs/wynnchayuan-neoforge-$v.jar \
  "$TMP/wynnchayuan-$v.jar"
```

發完用 `gh release view v$v --json assets --jq '.assets[].name'` 對一次三個名字都在。
Modrinth／CurseForge 傳 fabric 與 neoforge 那兩顆就好。
