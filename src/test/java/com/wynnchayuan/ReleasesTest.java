package com.wynnchayuan;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.wynnchayuan.platform.GameLine;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static com.wynnchayuan.Check.check;
import static com.wynnchayuan.Check.failures;

public final class ReleasesTest {

    private static final String MODERN = "26.4";

    public static void main(String[] args) throws Exception {
        JsonObject both = json("{\"latest\":\"1.0.11\",\"latestByMc\":{\"1.21.11\":\"1.0.11\",\"26.4\":\"1.0.12\"}}");
        check("★ 1.21.11 讀 latestByMc 自己那一條",
                latest(both, GameLine.LEGACY).equals(Optional.of("1.0.11")));
        check("★ 26.4 讀 latestByMc 自己那一條", latest(both, MODERN).equals(Optional.of("1.0.12")));

        JsonObject legacyOnly = json("{\"latest\":\"1.0.11\",\"latestByMc\":{\"1.21.11\":\"1.0.11\"}}");
        check("★ 26.4 沒有那一條就當作沒有新版", latest(legacyOnly, MODERN).isEmpty());
        check("1.21.11 有那一條照讀", latest(legacyOnly, GameLine.LEGACY).equals(Optional.of("1.0.11")));

        JsonObject old = json("{\"latest\":\"1.0.10\"}");
        check("★ 沒有 latestByMc 時 1.21.11 退回讀 latest",
                latest(old, GameLine.LEGACY).equals(Optional.of("1.0.10")));
        check("★ 沒有 latestByMc 時 26.4 不拿 latest（那是 1.21.11 的版本）", latest(old, MODERN).isEmpty());

        JsonObject modernOnly = json("{\"latest\":\"1.0.11\",\"latestByMc\":{\"26.4\":\"1.0.12\"}}");
        check("latestByMc 少了 1.21.11 那條時 1.21.11 退回讀 latest",
                latest(modernOnly, GameLine.LEGACY).equals(Optional.of("1.0.11")));

        JsonObject brokenNumber = json("{\"latest\":\"1.0.11\",\"latestByMc\":{\"1.21.11\":12,\"26.4\":[\"1.0.12\"]}}");
        check("★ 那一條不是字串：1.21.11 退回 latest、26.4 沒有新版",
                latest(brokenNumber, GameLine.LEGACY).equals(Optional.of("1.0.11"))
                        && latest(brokenNumber, MODERN).isEmpty());
        JsonObject brokenShape = json("{\"latest\":\"1.0.11\",\"latestByMc\":\"1.0.12\"}");
        check("★ latestByMc 不是物件：1.21.11 退回 latest、26.4 沒有新版",
                latest(brokenShape, GameLine.LEGACY).equals(Optional.of("1.0.11"))
                        && latest(brokenShape, MODERN).isEmpty());
        JsonObject blank = json("{\"latest\":\" \",\"latestByMc\":{\"1.21.11\":\"\",\"26.4\":null}}");
        check("空字串與 null 都當作沒有", latest(blank, GameLine.LEGACY).isEmpty() && latest(blank, MODERN).isEmpty());
        JsonObject latestBroken = json("{\"latest\":{\"v\":\"1.0.11\"}}");
        check("latest 本身壞掉也不會丟例外", latest(latestBroken, GameLine.LEGACY).isEmpty());

        check("沒有資料或不知道版本線就沒有新版", Releases.latestFor(null, GameLine.LEGACY).isEmpty()
                && Releases.latestFor(both, null).isEmpty() && Releases.latestFor(both, "").isEmpty());
        check("不認得的版本線沒有新版", latest(both, "1.21.1").isEmpty());

        JsonObject shipped = json(Files.readString(Path.of("version.json"), StandardCharsets.UTF_8));
        check("★ 打包的 version.json：1.21.11 那條跟 latest 一樣（舊版只讀 latest）",
                latest(shipped, GameLine.LEGACY).equals(Optional.of(shipped.get("latest").getAsString())));

        if (failures > 0) {
            System.out.println(failures + " 項沒過");
            System.exit(1);
        }
        System.out.println("全部通過");
    }

    private static Optional<String> latest(JsonObject release, String line) {
        return Releases.latestFor(release, line);
    }

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }
}
