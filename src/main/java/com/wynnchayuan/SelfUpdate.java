package com.wynnchayuan;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.wynnchayuan.client.T;
import com.wynnchayuan.translate.ErrorDebug;
import com.wynnchayuan.platform.GameLine;
import com.wynnchayuan.platform.Loader;
import com.wynnchayuan.platform.Platform;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.MutableComponent;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

// 遊戲開著換 jar 會 ZipException；Windows 刪不掉開著的檔
public final class SelfUpdate {

    private SelfUpdate() {}

    public enum State { IDLE, DOWNLOADING, READY, FAILED }

    private static final String BASE = "https://github.com/LyuChaCha/WynnChaYuan/releases/download/";

    private static final long MAX_BYTES = 300L * 1024 * 1024;

    private static volatile State state = State.IDLE;
    private static volatile int percent = -1;
    private static volatile String target;

    private record Pending(Path fresh, Path old) {}

    private static volatile Pending pending;

    public static State state() {
        return state;
    }

    public static int percent() {
        return percent;
    }

    public static String target() {
        return target;
    }

    static String assetUrl(String version) {
        String line = runningLine();
        return line == null ? null : assetUrl(Platform.get().loader(), line, version);
    }

    static String assetUrl(Loader loader, String version) {
        return assetUrl(loader, GameLine.LEGACY, version);
    }

    static String assetUrl(Loader loader, String line, String version) {
        return BASE + "v" + version + "/" + loader.assetName(version, line);
    }

    private static String runningLine() {
        return GameLine.current().orElse(null);
    }

    static boolean plausibleVersion(String version) {
        return version != null && version.matches("[0-9A-Za-z._+-]{1,40}") && !version.contains("..");
    }

    public static boolean available() {
        return NetworkGate.online() && ownJar() != null && runningLine() != null;
    }

    static void trace(String message) {
        String line = LocalDateTime.now().withNano(0) + " " + message;
        ModLog.info("更新：" + message);
        Path dir = WynnChaYuan.configDir();
        if (dir == null) {
            return;
        }
        try {
            Path file = dir.resolve(LOG);
            List<String> lines = Files.isRegularFile(file)
                    ? new ArrayList<>(Files.readAllLines(file, StandardCharsets.UTF_8))
                    : new ArrayList<>();
            lines.add(line);
            if (lines.size() > LOG_LINES) {
                lines = lines.subList(lines.size() - LOG_LINES, lines.size());
            }
            Files.write(file, lines, StandardCharsets.UTF_8);
        } catch (Throwable failure) {
            ErrorDebug.note("SelfUpdate#trace", null, failure);
        }
    }

    public static void noteScreenOpened() {
        String newer = Releases.newer();
        if (newer == null || newer.equals(screenNoted)) {
            return;
        }
        screenNoted = newer;
        trace("打開更新說明：有新版 " + newer + "，「直接更新」"
                + (available() ? "會出現（jar 在 " + ownJar() + "）"
                        : runningLine() == null ? "不會出現：不知道正在跑的 Minecraft 版本"
                        : "不會出現：找不到自己的 jar（模組來源 " + originOf() + "）"));
    }

    private static volatile String screenNoted;

    private static final String LOG = "update-log.txt";
    private static final int LOG_LINES = 200;

    private static String originOf() {
        try {
            return Platform.get().modOrigin(WynnChaYuan.MOD_ID);
        } catch (Throwable t) {
            return t.toString();
        }
    }

    static Path ownJar() {
        try {
            return Platform.get().modJar(WynnChaYuan.MOD_ID)
                    .filter(path -> Files.isRegularFile(path)
                            && path.getFileName().toString().endsWith(".jar"))
                    .orElse(null);
        } catch (Throwable t) {
            ErrorDebug.note("SelfUpdate#ownJar", null, t);
            return null;
        }
    }

    static Path holding(Path configDir, String version) {
        return holding(configDir, version, Platform.get().loader(), runningLine());
    }

    static Path holding(Path configDir, String version, Loader loader) {
        return holding(configDir, version, loader, GameLine.LEGACY);
    }

    static Path holding(Path configDir, String version, Loader loader, String line) {
        return configDir.resolve("update").resolve(loader.assetName(version, line));
    }

    public static synchronized void start(String version) {
        trace("按下更新：要更新到 " + version + "，目前是 " + WynnChaYuan.version() + "，狀態 " + state);
        if (state == State.DOWNLOADING || state == State.READY) {
            return;
        }
        if (!NetworkGate.online()) {
            trace("連線功能沒有同意，不下載");
            return;
        }
        if (!plausibleVersion(version)) {
            trace("版本號不合理，不下載：" + version);
            return;
        }
        String line = runningLine();
        if (line == null) {
            trace("不知道正在跑的 Minecraft 版本，不下載（怕裝到別的版本線的 jar）");
            state = State.FAILED;
            return;
        }
        Path old = ownJar();
        Path configDir = WynnChaYuan.configDir();
        if (old == null || configDir == null) {
            trace("沒辦法更新：自己的 jar＝" + old + "（模組來源 " + originOf() + "），設定資料夾＝" + configDir);
            state = State.FAILED;
            return;
        }
        state = State.DOWNLOADING;
        percent = -1;
        target = version;
        Thread worker = new Thread(() -> run(version, line, old, holding(configDir, version, Platform.get().loader(), line)),
                "WynnChaYuan-update");
        worker.setDaemon(true);
        worker.start();
    }

    private static void run(String version, String line, Path old, Path fresh) {
        Path part = fresh.resolveSibling(fresh.getFileName() + ".part");
        try {
            Files.createDirectories(fresh.getParent());
            String url = assetUrl(Platform.get().loader(), line, version);
            trace("開始下載 " + url);
            download(url, part);
            if (!isRelease(part, version, Platform.get().loader(), line)) {
                throw new IOException("下載回來的不是 Minecraft " + line + " 用的 " + version + " jar");
            }
            SafeFiles.moveAtomically(part, fresh);
            pending = new Pending(fresh, old);
            percent = 100;
            state = State.READY;
            trace("下載完成（" + Files.size(fresh) + " bytes），關遊戲時寫進 " + old);
        } catch (Throwable t) {
            trace("下載失敗：" + t);
            try {
                Files.deleteIfExists(part);
            } catch (Exception failure) {
                ErrorDebug.note("SelfUpdate#run", null, failure);
            }
            ErrorDebug.note("update.download", version, t);
            state = State.FAILED;
        }
    }

    private static void download(String url, Path to) throws Exception {
        try (HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build()) {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofMinutes(10))
                    .header("User-Agent", "WynnChaYuan")
                    .GET()
                    .build();
            HttpResponse<InputStream> response =
                    client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() != 200) {
                throw new IOException("HTTP " + response.statusCode());
            }
            long total = response.headers().firstValueAsLong("Content-Length").orElse(-1L);
            if (total > MAX_BYTES) {
                throw new IOException("檔案大得不合理：" + total);
            }
            long done = 0;
            try (InputStream in = response.body();
                 OutputStream out = Files.newOutputStream(to, StandardOpenOption.CREATE,
                         StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
                byte[] buffer = new byte[64 * 1024];
                int n;
                while ((n = in.read(buffer)) >= 0) {
                    out.write(buffer, 0, n);
                    done += n;
                    if (done > MAX_BYTES) {
                        throw new IOException("檔案大得不合理");
                    }
                    if (total > 0) {
                        percent = (int) Math.min(99, done * 100 / total);
                    }
                }
            }
            if (total > 0 && done != total) {
                throw new IOException("只下載到 " + done + " / " + total);
            }
        }
    }

    static boolean isRelease(Path jar, String version) {
        return isRelease(jar, version, Platform.get().loader(), runningLine());
    }

    static boolean isRelease(Path jar, String version, Loader loader) {
        return isRelease(jar, version, loader, null);
    }

    static boolean isRelease(Path jar, String version, Loader loader, String line) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry entry = zip.getEntry(loader.descriptor());
            if (entry == null) {
                return false;
            }
            String descriptor;
            try (InputStream in = zip.getInputStream(entry)) {
                descriptor = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            return switch (loader) {
                case FABRIC -> fabricRelease(descriptor, version, line);
                case NEOFORGE -> neoForgeRelease(descriptor, version, line);
            };
        } catch (Throwable t) {
            ErrorDebug.note("SelfUpdate#isRelease", null, t);
            return false;
        }
    }

    private static boolean fabricRelease(String descriptor, String version, String line) {
        JsonObject mod = JsonParser.parseString(descriptor).getAsJsonObject();
        return WynnChaYuan.MOD_ID.equals(mod.get("id").getAsString())
                && version.equals(mod.get("version").getAsString())
                && (line == null || GameLine.accepts(fabricMinecraft(mod), line));
    }

    private static String fabricMinecraft(JsonObject mod) {
        if (!mod.has("depends") || !mod.get("depends").isJsonObject()) {
            return null;
        }
        JsonObject depends = mod.getAsJsonObject("depends");
        return depends.has("minecraft") ? depends.get("minecraft").toString() : null;
    }

    private static final Pattern TOML_MOD_ID = Pattern.compile("(?m)^\\s*modId\\s*=\\s*\"([^\"]*)\"");
    private static final Pattern TOML_VERSION = Pattern.compile("(?m)^\\s*version\\s*=\\s*\"([^\"]*)\"");

    private static final Pattern TOML_MINECRAFT_RANGE = Pattern.compile(
            "(?s)modId\\s*=\\s*\"minecraft\".*?versionRange\\s*=\\s*\"([^\"]*)\"");

    private static boolean neoForgeRelease(String toml, String version, String line) {
        if (line != null) {
            Matcher range = TOML_MINECRAFT_RANGE.matcher(toml);
            if (!range.find() || !GameLine.accepts(range.group(1), line)) {
                return false;
            }
        }
        int start = toml.indexOf("[[mods]]");
        if (start < 0) {
            return false;
        }
        int end = toml.indexOf("[[", start + "[[mods]]".length());
        String mod = toml.substring(start, end < 0 ? toml.length() : end);
        Matcher id = TOML_MOD_ID.matcher(mod);
        Matcher ver = TOML_VERSION.matcher(mod);
        return id.find() && WynnChaYuan.MOD_ID.equals(id.group(1))
                && ver.find() && version.equals(ver.group(1));
    }

    public static void applyPending() {
        Pending p = pending;
        if (p != null) {
            pending = null;
            trace("關遊戲，把 " + p.fresh() + " 寫進 " + p.old());
            trace(apply(p.fresh(), p.old()) ? "套用成功，下次開遊戲就是新版" : "套用失敗，新檔留在 update 資料夾");
        }
    }

    static boolean apply(Path fresh, Path old) {
        try {
            if (!Files.isRegularFile(fresh) || !Files.isRegularFile(old)) {
                return false;
            }
            try (InputStream in = Files.newInputStream(fresh);
                 OutputStream out = Files.newOutputStream(old,
                         StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
                in.transferTo(out);
            }
            Files.deleteIfExists(fresh);
            return true;
        } catch (Throwable t) {
            trace("寫不進去：" + t);
            return false;
        }
    }

    public static Path leftover(Path configDir, String running) {
        String line = runningLine();
        return line == null ? null : leftover(configDir, running, Platform.get().loader(), line);
    }

    static Path leftover(Path configDir, String running, Loader loader) {
        return leftover(configDir, running, loader, null);
    }

    static Path leftover(Path configDir, String running, Loader loader, String line) {
        try {
            Path dir = configDir.resolve("update");
            if (!Files.isDirectory(dir)) {
                return null;
            }
            Path found = null;
            String foundVersion = null;
            List<Path> files;
            try (var listing = Files.list(dir)) {
                files = listing.sorted().toList();
            }
            for (Path file : files) {
                String version = Loader.versionOf(file.getFileName().toString()).orElse(null);
                if (version == null || version.equals(running) || !isRelease(file, version, loader, line)) {
                    Files.deleteIfExists(file);
                    continue;
                }
                if (found == null || Releases.isNewer(version, foundVersion)
                        || version.equals(foundVersion) && file.equals(holding(configDir, version, loader,
                                line == null ? GameLine.LEGACY : line))) {
                    if (found != null) {
                        Files.deleteIfExists(found);
                    }
                    found = file;
                    foundVersion = version;
                } else {
                    Files.deleteIfExists(file);
                }
            }
            return found;
        } catch (Throwable t) {
            ErrorDebug.note("SelfUpdate#leftover", null, t);
            return null;
        }
    }

    private static volatile boolean leftoverTold;

    public static void tellLeftover(Minecraft client) {
        if (leftoverTold || client == null || client.player == null) {
            return;
        }
        leftoverTold = true;
        if (state != State.IDLE) {
            return;
        }
        Path configDir = WynnChaYuan.configDir();
        Path file = configDir == null ? null : leftover(configDir, WynnChaYuan.version());
        if (file == null) {
            return;
        }
        ModChat.say(client, T.c("chat.update.leftover", file.getFileName().toString())
                .withStyle(ChatFormatting.YELLOW));
    }

    public static void startFromChat(Minecraft client) {
        if (!NetworkGate.online()) {
            chat(client, T.c("chat.update.offline"), ChatFormatting.YELLOW);
            return;
        }
        String latest = Releases.newer();
        if (latest == null) {
            chat(client, T.c("chat.update.none"), ChatFormatting.AQUA);
            return;
        }
        if (!available()) {
            chat(client, T.c("chat.update.unavailable"), ChatFormatting.YELLOW);
            return;
        }
        if (state == State.READY) {
            chat(client, T.c("chat.update.ready", latest), ChatFormatting.GREEN);
            return;
        }
        start(latest);
        if (state == State.FAILED) {
            chat(client, T.c("chat.update.failed"), ChatFormatting.RED);
            return;
        }
        announce = true;
        chat(client, T.c("chat.update.started", latest), ChatFormatting.AQUA);
    }

    public static void announceProgress(Minecraft client) {
        if (!announce || client == null || client.player == null) {
            return;
        }
        if (state == State.READY) {
            announce = false;
            chat(client, T.c("chat.update.ready", target), ChatFormatting.GREEN);
        } else if (state == State.FAILED) {
            announce = false;
            chat(client, T.c("chat.update.failed"), ChatFormatting.RED);
        }
    }

    private static volatile boolean announce;

    private static void chat(Minecraft client, MutableComponent line, ChatFormatting colour) {
        ModChat.say(client, line.withStyle(colour));
    }

    static void reset() {
        state = State.IDLE;
        percent = -1;
        target = null;
        pending = null;
    }

    static void copy(Path from, Path to) throws IOException {
        Files.createDirectories(to.getParent());
        Files.copy(from, to, StandardCopyOption.REPLACE_EXISTING);
    }
}
