package com.wynnchayuan.font;

import com.wynnchayuan.translate.ErrorDebug;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

public final class FontCatalog {

    public static final String MINECRAFT = "minecraft";

    public static final String SOURCE_HAN = "source-han-sans";

    public static final String DEFAULT = SOURCE_HAN;

    public static final String FOLLOW = "follow";

    public static final String LATIN = "latin:";

    public static final String FILE = "file:";

    public static final String FOLDER = "fonts";

    static final String README = "README.txt";

    static final long MAX_BYTES = 80L << 20;

    private static final List<String> EXTENSIONS = List.of(".ttf", ".otf", ".ttc", ".otc");

    private static final long SCAN_TTL_MS = 2000L;

    public enum Kind { MINECRAFT, BUNDLED, FILE, FOLLOW }

    public enum Problem { NONE, EMPTY, TOO_LARGE, NOT_A_FONT, WEB_FONT, UNREADABLE }

    public record Entry(String id, Kind kind, String name, Path file, String format, Problem problem) {

        public boolean usable() {
            return problem == Problem.NONE;
        }
    }

    private record Scan(Path folder, long at, List<Entry> files) {}

    private static volatile Scan last;

    private FontCatalog() {}

    public static Path folder(Path configDir) {
        return configDir.resolve(FOLDER);
    }

    public static void prepare(Path configDir) {
        if (configDir == null) {
            return;
        }
        Path dir = folder(configDir);
        try {
            Files.createDirectories(dir);
            Path readme = dir.resolve(README);
            if (!Files.exists(readme)) {
                Files.writeString(readme, readmeText(), StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            ErrorDebug.note("FontCatalog#prepare", null, e);
        }
    }

    static String readmeText() {
        return """
                WynnChaYuan 字型資料夾 / Font folder

                把字型檔放進這個資料夾，回到遊戲打開設定（/wcy 或 Mod Menu）→「外觀」→「字型」就能選。
                支援 .ttf、.otf、.ttc、.otc（TrueType 或 OpenType 外框）；.woff／.woff2 網頁字型不行，要先轉成 .ttf。
                「中文字型」管中日韓文字；「英文字型」管英文字母、數字與半形標點，預設跟中文字型同一套。
                Wynncraft 的圖示永遠不換。字型缺的字會依序用中文字型、原本的字補上。
                每個字型可以各自調大小與上下位置；放進新檔案後重開設定畫面就會出現。
                請只放你有權使用的字型。

                Drop font files here, then pick them in the settings screen (/wcy or Mod Menu) → Appearance → Font.
                Supported: .ttf, .otf, .ttc, .otc (TrueType or OpenType outlines). Web fonts (.woff/.woff2) need converting to .ttf first.
                "CJK font" draws Chinese, Japanese and Korean text; "Latin font" draws letters, digits and punctuation
                and follows the CJK font unless you pick another one. Wynncraft icons never change.
                Characters a font lacks fall back to the CJK font, then the normal font. Size and position can be adjusted per font.
                """;
    }

    public static String normalise(String id) {
        String v = id == null ? "" : id.strip();
        return v.isEmpty() ? DEFAULT : v;
    }

    public static String normaliseLatin(String id) {
        String v = id == null ? "" : id.strip();
        return v.isEmpty() || SOURCE_HAN.equals(v) ? FOLLOW : v;
    }

    public static boolean isFile(String id) {
        return id != null && id.startsWith(FILE);
    }

    public static String latinKey(String id) {
        return LATIN + id;
    }

    public static List<Entry> latinList(Path configDir) {
        List<Entry> out = new ArrayList<>();
        out.add(new Entry(FOLLOW, Kind.FOLLOW, "", null, "", Problem.NONE));
        out.add(new Entry(MINECRAFT, Kind.MINECRAFT, "", null, "", Problem.NONE));
        if (configDir != null) {
            out.addAll(files(folder(configDir)));
        }
        return out;
    }

    public static List<Entry> list(Path configDir) {
        List<Entry> out = new ArrayList<>();
        out.add(new Entry(MINECRAFT, Kind.MINECRAFT, "", null, "", Problem.NONE));
        out.add(new Entry(SOURCE_HAN, Kind.BUNDLED, "Source Han Sans", null, "TTF", Problem.NONE));
        if (configDir != null) {
            out.addAll(files(folder(configDir)));
        }
        return out;
    }

    public static Optional<Entry> find(Path configDir, String id) {
        String want = normalise(id);
        return list(configDir).stream().filter(e -> e.id().equals(want)).findFirst();
    }

    public static void forget() {
        last = null;
    }

    static List<Entry> files(Path dir) {
        long now = System.currentTimeMillis();
        Scan seen = last;
        if (seen != null && seen.folder().equals(dir) && now - seen.at() < SCAN_TTL_MS) {
            return seen.files();
        }
        List<Entry> found = scan(dir);
        last = new Scan(dir, now, found);
        return found;
    }

    private static List<Entry> scan(Path dir) {
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> all = Files.list(dir)) {
            return all.filter(Files::isRegularFile)
                      .filter(FontCatalog::fontName)
                      .sorted(Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT)))
                      .map(FontCatalog::inspect)
                      .toList();
        } catch (IOException e) {
            ErrorDebug.note("FontCatalog#scan", null, e);
            return List.of();
        }
    }

    static boolean fontName(Path p) {
        String name = p.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.startsWith(".")) {
            return false;
        }
        return EXTENSIONS.stream().anyMatch(name::endsWith) || name.endsWith(".woff") || name.endsWith(".woff2");
    }

    static Entry inspect(Path file) {
        String name = file.getFileName().toString();
        String id = FILE + name;
        try {
            long size = Files.size(file);
            if (size <= 12) {
                return new Entry(id, Kind.FILE, name, file, "", Problem.EMPTY);
            }
            if (size > MAX_BYTES) {
                return new Entry(id, Kind.FILE, name, file, "", Problem.TOO_LARGE);
            }
            byte[] head = new byte[4];
            try (InputStream in = Files.newInputStream(file)) {
                if (in.readNBytes(head, 0, 4) < 4) {
                    return new Entry(id, Kind.FILE, name, file, "", Problem.EMPTY);
                }
            }
            String format = sniff(head);
            if (format == null) {
                return new Entry(id, Kind.FILE, name, file, "", Problem.NOT_A_FONT);
            }
            if (format.startsWith("WOFF")) {
                return new Entry(id, Kind.FILE, name, file, format, Problem.WEB_FONT);
            }
            return new Entry(id, Kind.FILE, name, file, format, Problem.NONE);
        } catch (IOException | RuntimeException e) {
            ErrorDebug.note("FontCatalog#inspect", name, e);
            return new Entry(id, Kind.FILE, name, file, "", Problem.UNREADABLE);
        }
    }

    static String sniff(byte[] head) {
        if (head == null || head.length < 4) {
            return null;
        }
        int tag = ((head[0] & 0xFF) << 24) | ((head[1] & 0xFF) << 16) | ((head[2] & 0xFF) << 8) | (head[3] & 0xFF);
        return switch (tag) {
            case 0x00010000, 0x74727565 -> "TTF";
            case 0x4F54544F -> "OTF";
            case 0x74746366 -> "TTC";
            case 0x774F4646 -> "WOFF";
            case 0x774F4632 -> "WOFF2";
            default -> null;
        };
    }
}
