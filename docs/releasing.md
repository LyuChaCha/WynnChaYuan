# 發版要上傳的檔案

`gradle --no-daemon clean build --continue` 之後會有兩顆 jar：

| 檔案 | 位置 |
|---|---|
| `wynnchayuan-fabric-<版本>.jar` | `fabric/build/libs/` |
| `wynnchayuan-neoforge-<版本>.jar` | `neoforge/build/libs/` |

GitHub release（tag `v<版本>`）只上傳這**兩顆**，檔名不要改：

1. `wynnchayuan-fabric-<版本>.jar`
2. `wynnchayuan-neoforge-<版本>.jar`

遊戲內更新下載的就是這兩顆，release 上的檔名要跟這裡一字不差。
（1.0.9 以前的版本下載的是舊檔名 `wynnchayuan-<版本>.jar`，已經不再提供；那些玩家要自己到 release 頁下載。）

```bash
v=<版本>
gh release create v$v --target <完整 SHA> --notes-file release.md \
  fabric/build/libs/wynnchayuan-fabric-$v.jar \
  neoforge/build/libs/wynnchayuan-neoforge-$v.jar
```

發完用 `gh release view v$v --json assets --jq '.assets[].name'` 對一次兩個名字都在。
Modrinth／CurseForge 也是傳這兩顆。
