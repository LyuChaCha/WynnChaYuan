package com.wynnchayuan.font;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Stream;

import static com.wynnchayuan.Check.check;
import static com.wynnchayuan.Check.failures;

public final class TextFontTest {

    private static final Path JAR_DIR = Path.of("src/main/resources/assets/wynnchayuan/font/text");
    private static final Path REPO_DIR = Path.of("fonts/han-sans");
    private static final Path TRANSLATIONS = Path.of("src/main/resources/assets/wynnchayuan/translations");
    private static final Map<String, String> LANG = Map.of("tc", "zh_tw", "sc", "zh_cn");

    private TextFontTest() {}

    private static void nonCjkLanguages() throws Exception {
        Path empty = Files.createTempDirectory("wcy-font-lang");
        for (String lang : java.util.List.of("en_us", "ru_ru", "es_es", "de_de", "fr_fr", "pt_br", "tr_tr",
                "vi_vn", "th_th", "zh_tw", "")) {
            BundledFont.Region region = BundledFont.region(lang);
            check("遊戲語言 " + lang + " 用 jar 裡的繁中字型，不必下載",
                    region == BundledFont.Region.TC
                            && BundledFont.phase(region, empty) == BundledFont.Phase.READY
                            && BundledFont.bytes(region, empty).isPresent());
        }
        check("簡中用 jar 裡的簡中字型", BundledFont.region("zh_cn") == BundledFont.Region.SC
                && BundledFont.bytes(BundledFont.Region.SC, empty).isPresent());
        check("日韓還沒下載時先用繁中", BundledFont.usable(BundledFont.Region.JP, empty) == BundledFont.Region.TC
                && BundledFont.usable(BundledFont.Region.KR, empty) == BundledFont.Region.TC);
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=== 內附的思源黑體 ===");
        JsonObject manifest = JsonParser.parseString(
                Files.readString(JAR_DIR.resolve("han-sans.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject files = manifest.getAsJsonObject("files");
        check("四個地區都有登記", files.keySet().containsAll(java.util.List.of("tc", "sc", "jp", "kr")));
        check("授權檔跟著字型一起附", Files.isRegularFile(JAR_DIR.resolve("OFL-han-sans.txt"))
                && Files.isRegularFile(REPO_DIR.resolve("LICENSE.txt")));
        long inJar = 0;
        for (Map.Entry<String, JsonElement> e : files.entrySet()) {
            JsonObject f = e.getValue().getAsJsonObject();
            boolean jar = f.get("inJar").getAsBoolean();
            Path file = (jar ? JAR_DIR : REPO_DIR).resolve(f.get("file").getAsString());
            byte[] data = Files.readAllBytes(file);
            check(e.getKey() + " 大小跟登記的一樣", data.length == f.get("size").getAsLong());
            check(e.getKey() + " SHA-256 跟登記的一樣",
                    HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data))
                            .equals(f.get("sha256").getAsString()));
            check(e.getKey() + " 是 TrueType 外框", "TTF".equals(FontCatalog.sniff(data)) && table(data, "glyf") >= 0);
            check(e.getKey() + " 字型名稱沒有保留名 Source", !names(data).contains("Source Han"));
            if (jar) {
                inJar += data.length;
                String lang = LANG.get(e.getKey());
                TreeSet<Integer> lacking = new TreeSet<>(corpus(lang));
                lacking.removeAll(cmap(data));
                f.get("unavailable").getAsString().codePoints().forEach(lacking::remove);
                StringBuilder sample = new StringBuilder();
                lacking.stream().limit(20).forEach(sample::appendCodePoint);
                check(lang + " 語料的中日韓字都收進字型（缺 " + lacking.size() + " 字：" + sample
                        + "；跑 tools/build-text-font.py 重裁）", lacking.isEmpty());
            }
        }
        check("打進 jar 的字型不到 3.2 MB（未壓縮 " + inJar + "）", inJar < 3_200_000L);
        nonCjkLanguages();
        warmLists();
        System.out.println(failures == 0 ? "TextFont: 全部通過" : "TextFont: " + failures + " 項失敗");
        System.exit(failures == 0 ? 0 : 1);
    }

    private static void warmLists() throws Exception {
        JsonObject warm = JsonParser.parseString(
                Files.readString(JAR_DIR.resolve("warm.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        for (String region : java.util.List.of("tc", "sc", "jp", "kr")) {
            String list = warm.has(region) ? warm.get(region).getAsString() : "";
            int[] cps = list.codePoints().toArray();
            check(region + " 預熱字表有字、都是中日韓字、不重複（" + cps.length + " 字）", cps.length > 1000
                    && java.util.Arrays.stream(cps).allMatch(CjkText::swappable)
                    && java.util.Arrays.stream(cps).distinct().count() == cps.length);
        }
        for (Map.Entry<String, String> e : LANG.entrySet()) {
            java.util.Set<Integer> listed = new java.util.HashSet<>();
            warm.get(e.getKey()).getAsString().codePoints().forEach(listed::add);
            long[] seen = new long[2];
            try (Stream<Path> walk = Files.walk(TRANSLATIONS.resolve(e.getValue()))) {
                for (Path p : walk.filter(x -> x.toString().endsWith(".json")).toList()) {
                    Files.readString(p, StandardCharsets.UTF_8).codePoints().filter(CjkText::swappable).forEach(cp -> {
                        seen[0]++;
                        if (listed.contains(cp)) {
                            seen[1]++;
                        }
                    });
                }
            }
            double share = seen[0] == 0 ? 1 : seen[1] / (double) seen[0];
            check(String.format(java.util.Locale.ROOT, "%s 預熱字表涵蓋語料 %.1f%% 的字（低於 97%% 要跑 tools/font-warm-list.py）",
                    e.getValue(), share * 100), share >= 0.97);
        }
    }

    private static TreeSet<Integer> corpus(String lang) throws Exception {
        TreeSet<Integer> out = new TreeSet<>();
        try (Stream<Path> walk = Files.walk(TRANSLATIONS.resolve(lang))) {
            for (Path p : walk.filter(x -> x.toString().endsWith(".json")).toList()) {
                collect(JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)), out);
            }
        }
        return out;
    }

    private static void collect(JsonElement el, TreeSet<Integer> out) {
        if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isString()) {
            el.getAsString().codePoints().filter(CjkText::swappable).forEach(out::add);
        } else if (el.isJsonObject()) {
            el.getAsJsonObject().entrySet().forEach(e -> collect(e.getValue(), out));
        } else if (el.isJsonArray()) {
            el.getAsJsonArray().forEach(x -> collect(x, out));
        }
    }

    private static int table(byte[] font, String tag) {
        ByteBuffer b = ByteBuffer.wrap(font);
        int count = b.getShort(4) & 0xFFFF;
        for (int i = 0; i < count; i++) {
            int at = 12 + i * 16;
            if (new String(font, at, 4, StandardCharsets.ISO_8859_1).equals(tag)) {
                return b.getInt(at + 8);
            }
        }
        return -1;
    }

    private static String names(byte[] font) {
        ByteBuffer b = ByteBuffer.wrap(font);
        int base = table(font, "name");
        int count = b.getShort(base + 2) & 0xFFFF;
        int strings = base + (b.getShort(base + 4) & 0xFFFF);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < count; i++) {
            int rec = base + 6 + i * 12;
            int platform = b.getShort(rec) & 0xFFFF;
            int id = b.getShort(rec + 6) & 0xFFFF;
            int len = b.getShort(rec + 8) & 0xFFFF;
            int off = b.getShort(rec + 10) & 0xFFFF;
            if (id == 1 || id == 4 || id == 6 || id == 16) {
                out.append(new String(font, strings + off, len,
                        platform == 3 ? StandardCharsets.UTF_16BE : StandardCharsets.ISO_8859_1)).append('\n');
            }
        }
        return out.toString();
    }

    private static TreeSet<Integer> cmap(byte[] font) {
        ByteBuffer b = ByteBuffer.wrap(font);
        int base = table(font, "cmap");
        int count = b.getShort(base + 2) & 0xFFFF;
        TreeSet<Integer> out = new TreeSet<>();
        for (int i = 0; i < count; i++) {
            int sub = base + b.getInt(base + 4 + i * 8 + 4);
            int format = b.getShort(sub) & 0xFFFF;
            if (format == 12) {
                long groups = b.getInt(sub + 12) & 0xFFFFFFFFL;
                for (int g = 0; g < groups; g++) {
                    int start = b.getInt(sub + 16 + g * 12);
                    int end = b.getInt(sub + 20 + g * 12);
                    for (int cp = start; cp <= end; cp++) {
                        out.add(cp);
                    }
                }
            } else if (format == 4) {
                int segs = (b.getShort(sub + 6) & 0xFFFF) / 2;
                int ends = sub + 14;
                int starts = ends + segs * 2 + 2;
                for (int s = 0; s < segs; s++) {
                    int end = b.getShort(ends + s * 2) & 0xFFFF;
                    int start = b.getShort(starts + s * 2) & 0xFFFF;
                    for (int cp = start; cp <= end && cp != 0xFFFF; cp++) {
                        out.add(cp);
                    }
                }
            }
        }
        return out;
    }
}
