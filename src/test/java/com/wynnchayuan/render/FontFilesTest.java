package com.wynnchayuan.render;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static com.wynnchayuan.Check.check;
import static com.wynnchayuan.Check.failures;

public final class FontFilesTest {

    private static final String NS = "wynnchayuan";
    private static final Path ASSETS = Path.of("src/main/resources/assets");
    private static final Path FONTS = ASSETS.resolve(NS).resolve("font");

    private FontFilesTest() {}

    public static void main(String[] args) throws IOException {
        System.out.println("=== 字型定義指到的檔案 ===");

        List<Path> specs;
        try (Stream<Path> walk = Files.walk(FONTS)) {
            specs = walk.filter(p -> p.toString().endsWith(".json")).sorted().toList();
        }
        check("找得到字型定義（" + specs.size() + " 份）", !specs.isEmpty());

        int checked = 0;
        for (Path spec : specs) {
            String name = FONTS.relativize(spec).toString().replace('\\', '/');
            JsonObject root;
            try {
                root = JsonParser.parseString(Files.readString(spec, StandardCharsets.UTF_8))
                        .getAsJsonObject();
            } catch (RuntimeException e) {
                check(name + " 讀得懂", false);
                continue;
            }
            if (!root.has("providers")) {
                continue;
            }
            for (JsonElement el : root.getAsJsonArray("providers")) {
                JsonObject provider = el.getAsJsonObject();
                String type = text(provider, "type");
                Optional<Path> file = ours(text(provider, "file"), type);
                if (file.isEmpty()) {
                    continue;
                }
                checked++;
                Path path = file.get();
                if (!Files.isRegularFile(path)) {
                    check(name + " 指到的 " + text(provider, "file") + " 真的在", false);
                    continue;
                }
                if ("ttf".equals(type)) {
                    check(name + " 的 " + path.getFileName() + " 是 TrueType 外框（CFF 會被 MC 拒絕）",
                            trueType(path));
                }
            }
        }
        check("檢查了 " + checked + " 個指到本模組檔案的 provider", checked > 0);

        System.out.println(failures == 0
                ? "FontFiles: 全部通過"
                : "FontFiles: " + failures + " 項失敗");
        if (failures > 0) {
            System.exit(1);
        }
    }

    private static Optional<Path> ours(String file, String type) {
        if (file == null || !file.startsWith(NS + ":")) {
            return Optional.empty();
        }
        String rel = file.substring(NS.length() + 1);
        return switch (type) {
            case "ttf" -> Optional.of(FONTS.resolve(rel));
            case "bitmap" -> Optional.of(ASSETS.resolve(NS).resolve("textures").resolve(rel));
            default -> Optional.empty();
        };
    }

    private static boolean trueType(Path path) {
        try (InputStream in = Files.newInputStream(path)) {
            byte[] tag = in.readNBytes(4);
            return tag.length == 4
                    && ((tag[0] == 0 && tag[1] == 1 && tag[2] == 0 && tag[3] == 0)
                        || new String(tag, StandardCharsets.ISO_8859_1).equals("true"));
        } catch (IOException e) {
            return false;
        }
    }

    private static String text(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        return el != null && el.isJsonPrimitive() ? el.getAsString() : null;
    }
}
