package com.wynnchayuan.font;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import static com.wynnchayuan.Check.check;
import static com.wynnchayuan.Check.failures;

public final class FontCatalogTest {

    private FontCatalogTest() {}

    public static void main(String[] args) throws Exception {
        System.out.println("=== 字型資料夾 ===");
        magic();
        folder();
        System.out.println(failures == 0 ? "FontCatalog: 全部通過" : "FontCatalog: " + failures + " 項失敗");
        System.exit(failures == 0 ? 0 : 1);
    }

    private static void magic() {
        check("TrueType 認得", "TTF".equals(FontCatalog.sniff(new byte[] {0, 1, 0, 0})));
        check("Mac 的 true 標頭也算 TrueType", "TTF".equals(FontCatalog.sniff("true".getBytes(StandardCharsets.ISO_8859_1))));
        check("OpenType CFF 認得", "OTF".equals(FontCatalog.sniff("OTTO".getBytes(StandardCharsets.ISO_8859_1))));
        check("字型集認得", "TTC".equals(FontCatalog.sniff("ttcf".getBytes(StandardCharsets.ISO_8859_1))));
        check("WOFF2 認得但另外標", "WOFF2".equals(FontCatalog.sniff("wOF2".getBytes(StandardCharsets.ISO_8859_1))));
        check("PNG 不是字型", FontCatalog.sniff(new byte[] {(byte) 0x89, 'P', 'N', 'G'}) == null);
        check("太短的標頭不當字型", FontCatalog.sniff(new byte[] {0, 1}) == null);
    }

    private static void folder() throws Exception {
        Path config = Files.createTempDirectory("wcy-fonts");
        try {
            check("資料夾還沒建時只有兩個內建選項", FontCatalog.list(config).size() == 2);
            FontCatalog.forget();
            FontCatalog.prepare(config);
            Path dir = FontCatalog.folder(config);
            Path readme = dir.resolve(FontCatalog.README);
            check("第一次就建好資料夾與說明檔", Files.isDirectory(dir) && Files.isRegularFile(readme));
            Files.writeString(readme, "mine");
            FontCatalog.prepare(config);
            check("說明檔被改過就不覆寫", "mine".equals(Files.readString(readme)));

            Files.write(dir.resolve("Good.ttf"), font(new byte[] {0, 1, 0, 0}));
            Files.write(dir.resolve("b-cff.OTF"), font("OTTO".getBytes(StandardCharsets.ISO_8859_1)));
            Files.write(dir.resolve("empty.ttf"), new byte[0]);
            Files.write(dir.resolve("photo.ttf"), font(new byte[] {(byte) 0x89, 'P', 'N', 'G'}));
            Files.write(dir.resolve("web.woff2"), font("wOF2".getBytes(StandardCharsets.ISO_8859_1)));
            Files.write(dir.resolve("notes.txt"), font(new byte[] {0, 1, 0, 0}));
            Files.write(dir.resolve(".hidden.ttf"), font(new byte[] {0, 1, 0, 0}));
            Files.createDirectories(dir.resolve("sub.ttf"));
            FontCatalog.forget();

            List<FontCatalog.Entry> all = FontCatalog.list(config);
            List<String> ids = all.stream().map(FontCatalog.Entry::id).toList();
            check("清單照順序：預設、內附、檔名排序（不分大小寫）", ids.equals(List.of(FontCatalog.MINECRAFT, FontCatalog.SOURCE_HAN,
                    "file:b-cff.OTF", "file:empty.ttf", "file:Good.ttf", "file:photo.ttf", "file:web.woff2")));
            check("TTF 可以用", problem(all, "file:Good.ttf") == FontCatalog.Problem.NONE);
            check("OTF 可以用", problem(all, "file:b-cff.OTF") == FontCatalog.Problem.NONE);
            check("空檔標成 EMPTY", problem(all, "file:empty.ttf") == FontCatalog.Problem.EMPTY);
            check("副檔名是 ttf 但內容不是字型", problem(all, "file:photo.ttf") == FontCatalog.Problem.NOT_A_FONT);
            check("網頁字型要轉檔", problem(all, "file:web.woff2") == FontCatalog.Problem.WEB_FONT);
            check("找得到指定的字型", FontCatalog.find(config, "file:Good.ttf").map(FontCatalog.Entry::usable).orElse(false));
            check("沒有的字型找不到", FontCatalog.find(config, "file:nope.ttf").isEmpty());
            check("minecraft 是原版字型",
                    FontCatalog.find(config, FontCatalog.MINECRAFT).map(e -> e.kind() == FontCatalog.Kind.MINECRAFT).orElse(false));
            check("空字串是預設的思源黑體",
                    FontCatalog.find(config, "").map(e -> e.kind() == FontCatalog.Kind.BUNDLED).orElse(false));
            List<String> latin = FontCatalog.latinList(config).stream().map(FontCatalog.Entry::id).toList();
            check("英文字型清單：跟隨、原版、資料夾裡同一批檔案（沒有思源黑體）", latin.equals(List.of(FontCatalog.FOLLOW,
                    FontCatalog.MINECRAFT, "file:b-cff.OTF", "file:empty.ttf", "file:Good.ttf", "file:photo.ttf",
                    "file:web.woff2")));
            check("英文字型的調整另存一格，不跟同一個檔案的中文字型共用",
                    !FontCatalog.latinKey("file:Good.ttf").equals("file:Good.ttf"));
            check("只有資料夾裡的檔案能當獨立的英文字型", FontCatalog.isFile("file:Good.ttf")
                    && !FontCatalog.isFile(FontCatalog.FOLLOW) && !FontCatalog.isFile(FontCatalog.MINECRAFT));
            check("說明檔有中英兩段",FontCatalog.readmeText().contains(".ttf") && FontCatalog.readmeText().contains("Font folder"));
        } finally {
            FontCatalog.forget();
            try (Stream<Path> walk = Files.walk(config)) {
                for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(p);
                }
            }
        }
    }

    private static byte[] font(byte[] head) {
        byte[] out = new byte[64];
        System.arraycopy(head, 0, out, 0, head.length);
        return out;
    }

    private static FontCatalog.Problem problem(List<FontCatalog.Entry> all, String id) {
        return all.stream().filter(e -> e.id().equals(id)).map(FontCatalog.Entry::problem).findFirst().orElse(null);
    }
}
