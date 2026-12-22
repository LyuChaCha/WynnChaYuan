package com.wynnchayuan.font;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.wynnchayuan.ModLog;
import com.wynnchayuan.SafeFiles;
import com.wynnchayuan.translate.ErrorDebug;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class BundledFont {

    public enum Region { TC, SC, JP, KR }

    public enum Phase { READY, MISSING, DOWNLOADING, FAILED }

    public record Piece(Region region, String file, String sha256, long size, boolean inJar) {}

    static final String DIR = "/assets/wynnchayuan/font/text/";

    static final String MANIFEST = "han-sans.json";

    public static final String CACHE = "font-cache";

    static final List<String> SOURCES = List.of(
            "https://raw.githubusercontent.com/LyuChaCha/WynnChaYuan/main/fonts/han-sans/",
            "https://cdn.jsdelivr.net/gh/LyuChaCha/WynnChaYuan@main/fonts/han-sans/");

    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    private static final Map<Region, Phase> PHASE = new ConcurrentHashMap<>();

    private static volatile Map<Region, Piece> pieces;

    private BundledFont() {}

    public static Region region(String lang) {
        String l = lang == null ? "" : lang.toLowerCase(Locale.ROOT);
        return switch (l) {
            case "zh_cn" -> Region.SC;
            case "ja_jp" -> Region.JP;
            case "ko_kr" -> Region.KR;
            default -> Region.TC;
        };
    }

    public static Map<Region, Piece> pieces() {
        Map<Region, Piece> known = pieces;
        if (known == null) {
            known = readManifest();
            pieces = known;
        }
        return known;
    }

    static Map<Region, Piece> readManifest() {
        Map<Region, Piece> out = new EnumMap<>(Region.class);
        try (InputStream in = BundledFont.class.getResourceAsStream(DIR + MANIFEST)) {
            if (in == null) {
                return out;
            }
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                                        .getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("files").entrySet()) {
                JsonObject f = e.getValue().getAsJsonObject();
                Region r = Region.valueOf(e.getKey().toUpperCase(Locale.ROOT));
                out.put(r, new Piece(r, f.get("file").getAsString(), f.get("sha256").getAsString(),
                        f.get("size").getAsLong(), f.get("inJar").getAsBoolean()));
            }
        } catch (Exception e) {
            ErrorDebug.note("BundledFont#readManifest", null, e);
        }
        return out;
    }

    public static Region usable(Region want, Path configDir) {
        Piece piece = pieces().get(want);
        if (piece == null) {
            return Region.TC;
        }
        if (piece.inJar() || cached(piece, configDir)) {
            return want;
        }
        return Region.TC;
    }

    public static Phase phase(Region region, Path configDir) {
        Piece piece = pieces().get(region);
        if (piece == null) {
            return Phase.FAILED;
        }
        if (piece.inJar() || cached(piece, configDir)) {
            return Phase.READY;
        }
        return PHASE.getOrDefault(region, Phase.MISSING);
    }

    public static Optional<byte[]> bytes(Region region, Path configDir) {
        Piece piece = pieces().get(region);
        if (piece == null) {
            return Optional.empty();
        }
        try {
            if (piece.inJar()) {
                try (InputStream in = BundledFont.class.getResourceAsStream(DIR + piece.file())) {
                    return in == null ? Optional.empty() : Optional.of(in.readAllBytes());
                }
            }
            Path file = cacheFile(piece, configDir);
            if (file == null || !Files.isRegularFile(file)) {
                return Optional.empty();
            }
            byte[] data = Files.readAllBytes(file);
            return matches(piece, data) ? Optional.of(data) : Optional.empty();
        } catch (Exception e) {
            ErrorDebug.note("BundledFont#bytes", region.name(), e);
            return Optional.empty();
        }
    }

    static Path cacheFile(Piece piece, Path configDir) {
        return configDir == null ? null : configDir.resolve(CACHE).resolve(piece.file());
    }

    private static boolean cached(Piece piece, Path configDir) {
        Path file = cacheFile(piece, configDir);
        try {
            return file != null && Files.isRegularFile(file) && Files.size(file) == piece.size();
        } catch (Exception e) {
            ErrorDebug.note("BundledFont#cached", piece.file(), e);
            return false;
        }
    }

    static boolean matches(Piece piece, byte[] data) {
        if (data == null || data.length != piece.size()) {
            return false;
        }
        try {
            byte[] sum = MessageDigest.getInstance("SHA-256").digest(data);
            return HexFormat.of().formatHex(sum).equalsIgnoreCase(piece.sha256());
        } catch (Exception e) {
            ErrorDebug.note("BundledFont#matches", piece.file(), e);
            return false;
        }
    }

    public static boolean startDownload(Region region, Path configDir, Runnable done) {
        Piece piece = pieces().get(region);
        if (piece == null || piece.inJar() || configDir == null) {
            return false;
        }
        if (PHASE.putIfAbsent(region, Phase.DOWNLOADING) == Phase.DOWNLOADING) {
            return false;
        }
        PHASE.put(region, Phase.DOWNLOADING);
        Thread worker = new Thread(() -> {
            boolean ok = fetch(piece, configDir);
            PHASE.put(region, ok ? Phase.READY : Phase.FAILED);
            ModLog.info(ok ? "字型 " + piece.file() + " 下載完成" : "字型 " + piece.file() + " 下載失敗，先用繁中版");
            if (done != null) {
                done.run();
            }
        }, "WynnChaYuan font download");
        worker.setDaemon(true);
        worker.start();
        return true;
    }

    static boolean fetch(Piece piece, Path configDir) {
        Path target = cacheFile(piece, configDir);
        try (HttpClient client = HttpClient.newBuilder()
                .connectTimeout(TIMEOUT)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build()) {
            for (String base : SOURCES) {
                try {
                    HttpRequest request = HttpRequest.newBuilder(URI.create(base + piece.file()))
                            .timeout(TIMEOUT)
                            .header("User-Agent", "WynnChaYuan")
                            .GET()
                            .build();
                    HttpResponse<byte[]> response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
                    if (response.statusCode() != 200 || !matches(piece, response.body())) {
                        continue;
                    }
                    Files.createDirectories(target.getParent());
                    Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
                    Files.write(tmp, response.body());
                    SafeFiles.moveAtomically(tmp, target);
                    return true;
                } catch (Exception e) {
                    ErrorDebug.note("BundledFont#fetch", base, e);
                }
            }
        } catch (Exception e) {
            ErrorDebug.note("BundledFont#fetch", piece.file(), e);
        }
        return false;
    }
}
