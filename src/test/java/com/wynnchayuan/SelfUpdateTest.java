package com.wynnchayuan;

import com.wynnchayuan.game.Game;
import com.wynnchayuan.platform.GameLine;
import com.wynnchayuan.platform.Loader;
import com.wynnchayuan.platform.Platform;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static com.wynnchayuan.Check.check;
import static com.wynnchayuan.Check.failures;

public final class SelfUpdateTest {

    public static void main(String[] args) throws Exception {
        Path tmp = Files.createTempDirectory("wcy-selfupdate");

        check("★ 比目前新才算有更新", Releases.isNewer("1.0.6", "1.0.5")
                && Releases.isNewer("1.0.5_1", "1.0.5") && Releases.isNewer("1.1.0", "1.0.9"));
        check("★ 舊版或同版不算更新，不會降版", !Releases.isNewer("1.0.5", "1.0.6")
                && !Releases.isNewer("1.0.6", "1.0.6") && !Releases.isNewer("1.0.5", "1.0.5_1"));

        String url = SelfUpdate.assetUrl(Loader.FABRIC, "1.0.12");
        check("★ Fabric 版下載帶 fabric 與 +mc1.21.11 的那一顆（實際 " + url + "）",
                url.equals("https://github.com/LyuChaCha/WynnChaYuan/releases/download/"
                        + "v1.0.12/wynnchayuan-fabric-1.0.12+mc1.21.11.jar"));
        String neoUrl = SelfUpdate.assetUrl(Loader.NEOFORGE, "1.0.12");
        check("★ NeoForge 版下載自己那一顆，也帶 +mc1.21.11（實際 " + neoUrl + "）",
                neoUrl.equals("https://github.com/LyuChaCha/WynnChaYuan/releases/download/"
                        + "v1.0.12/wynnchayuan-neoforge-1.0.12+mc1.21.11.jar"));
        check("沒指定載入器時照目前的載入器與版本線（" + Platform.get().loader() + "）",
                java.util.Objects.equals(SelfUpdate.assetUrl("1.0.1_1"), GameLine.current()
                        .map(line -> SelfUpdate.assetUrl(Platform.get().loader(), line, "1.0.1_1")).orElse(null)));
        check("一般的版本號過得了", SelfUpdate.plausibleVersion("1.0.1_1")
                && SelfUpdate.plausibleVersion("1.2.0") && SelfUpdate.plausibleVersion("0.9.0-beta.2"));
        for (String bad : new String[] {null, "", "1.0/../../evil", "1.0?x=1", "1.0#a", "..",
                "1.0 1", "a".repeat(41), "1.0%2f", "1.0\\x"}) {
            check("★ 怪版本號不收（" + bad + "）", !SelfUpdate.plausibleVersion(bad));
        }
        check("下載放在設定資料夾底下的 update，不放 mods",
                SelfUpdate.holding(tmp, "1.2.0", Loader.FABRIC)
                        .equals(tmp.resolve("update").resolve("wynnchayuan-fabric-1.2.0+mc1.21.11.jar"))
                        && SelfUpdate.holding(tmp, "1.2.0", Loader.NEOFORGE)
                        .equals(tmp.resolve("update").resolve("wynnchayuan-neoforge-1.2.0+mc1.21.11.jar")));
        check("★ 新舊檔名都認得出版本",
                Loader.versionOf("wynnchayuan-1.0.9.jar").orElse("").equals("1.0.9")
                        && Loader.versionOf("wynnchayuan-fabric-1.0.9_1.jar").orElse("").equals("1.0.9_1")
                        && Loader.versionOf("wynnchayuan-neoforge-1.1.0.jar").orElse("").equals("1.1.0")
                        && Loader.versionOf("wynnchayuan-fabric-1.0.12+mc1.21.11.jar").orElse("").equals("1.0.12")
                        && Loader.versionOf("wynnchayuan-neoforge-1.0.12_1+mc1.21.11.jar").orElse("").equals("1.0.12_1"));
        for (String other : new String[] {"wynntils-4.2.8-fabric+MC-1.21.11.jar", "wynnchayuan-.jar",
                "wynnchayuan-fabric-1.0.9.jar.part", "wynnchayuanplus-1.0.jar", "wynnchayuan-1.0.zip", null}) {
            check("★ 不是我們的檔名不認（" + other + "）", Loader.versionOf(other).isEmpty());
        }

        Path good = jar(tmp.resolve("good.jar"), "wynnchayuan", "1.2.0", 4000);
        check("模組 ID 與版本都對的 jar 過得了", SelfUpdate.isRelease(good, "1.2.0"));
        check("★ 版本不對的不收", !SelfUpdate.isRelease(good, "1.2.1"));
        check("★ 別的模組不收",
                !SelfUpdate.isRelease(jar(tmp.resolve("other.jar"), "wynntils", "1.2.0", 100), "1.2.0"));
        Path page = tmp.resolve("page.jar");
        Files.writeString(page, "<html><body>Not Found</body></html>");
        check("★ 錯誤頁面（不是 zip）不收", !SelfUpdate.isRelease(page, "1.2.0"));
        byte[] whole = Files.readAllBytes(good);
        Path half = tmp.resolve("half.jar");
        Files.write(half, Arrays.copyOf(whole, whole.length / 2));
        check("★ 下載到一半的檔不收", !SelfUpdate.isRelease(half, "1.2.0"));
        Path bare = tmp.resolve("bare.jar");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(bare))) {
            zip.putNextEntry(new ZipEntry("readme.txt"));
            zip.write("x".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        check("★ 沒有 fabric.mod.json 的 zip 不收", !SelfUpdate.isRelease(bare, "1.2.0"));
        check("不存在的檔不收", !SelfUpdate.isRelease(tmp.resolve("nope.jar"), "1.2.0"));

        Path fabricJar = jar(tmp.resolve("fabric.jar"), Loader.FABRIC, "wynnchayuan", "1.2.0", 100);
        Path neoJar = jar(tmp.resolve("neoforge.jar"), Loader.NEOFORGE, "wynnchayuan", "1.2.0", 100);
        check("Fabric 的 jar 是 Fabric 的更新", SelfUpdate.isRelease(fabricJar, "1.2.0", Loader.FABRIC));
        check("NeoForge 的 jar 是 NeoForge 的更新", SelfUpdate.isRelease(neoJar, "1.2.0", Loader.NEOFORGE));
        check("★ 載入器不對的 jar 不收",
                !SelfUpdate.isRelease(fabricJar, "1.2.0", Loader.NEOFORGE)
                        && !SelfUpdate.isRelease(neoJar, "1.2.0", Loader.FABRIC));
        check("★ NeoForge 版本不對的不收", !SelfUpdate.isRelease(neoJar, "1.2.1", Loader.NEOFORGE));
        check("★ NeoForge 別的模組不收", !SelfUpdate.isRelease(
                jar(tmp.resolve("neo-other.jar"), Loader.NEOFORGE, "wynntils", "1.2.0", 100), "1.2.0", Loader.NEOFORGE));
        Path depOnly = tmp.resolve("neo-dep.jar");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(depOnly))) {
            zip.putNextEntry(new ZipEntry(Loader.NEOFORGE.descriptor()));
            zip.write(("[[mods]]\nmodId = \"wynnchayuan\"\nversion = \"9.9.9\"\n"
                    + "[[dependencies.wynnchayuan]]\nmodId = \"wynntils\"\nversion = \"1.2.0\"\n")
                    .getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        check("★ 版本只認 [[mods]] 那一段，依賴裡的不算", !SelfUpdate.isRelease(depOnly, "1.2.0", Loader.NEOFORGE));

        Loader running = Platform.get().loader();
        Path mods = Files.createDirectories(tmp.resolve("mods"));
        Path old = jar(mods.resolve("wynnchayuan-1.0.1_1.jar"), "wynnchayuan", "1.0.1_1", 9000);
        Path fresh = SelfUpdate.holding(tmp, "1.2.0", running);
        SelfUpdate.copy(good, fresh);
        check("套用成功", SelfUpdate.apply(fresh, old));
        check("★ 舊檔的位置現在是新版（比舊檔短也不留尾巴）",
                Arrays.equals(Files.readAllBytes(old), whole) && SelfUpdate.isRelease(old, "1.2.0"));
        check("mods 裡還是只有那一個檔", count(mods) == 1);
        check("暫放的那一份刪掉了", !Files.exists(fresh));
        check("沒有東西可套用時回 false，舊檔不動",
                !SelfUpdate.apply(fresh, old) && SelfUpdate.isRelease(old, "1.2.0"));
        SelfUpdate.copy(good, fresh);
        Path gone = mods.resolve("wynnchayuan-gone.jar");
        check("★ 舊檔不在就不套用，也不新建", !SelfUpdate.apply(fresh, gone) && !Files.exists(gone));
        check("套用不成時新檔留著", Files.exists(fresh));

        Path found = SelfUpdate.leftover(tmp, "1.0.1_1", running);
        check("★ 沒套用成功的新版下次看得到（實際 " + found + "）", fresh.equals(found));
        check("已經在跑那一版的話，留下的檔清掉",
                SelfUpdate.leftover(tmp, "1.2.0", running) == null && !Files.exists(fresh));
        Path dir = tmp.resolve("update");
        Files.write(dir.resolve("wynnchayuan-1.3.0.jar.part"), new byte[10]);
        Files.write(dir.resolve("wynnchayuan-1.3.0.jar"), Arrays.copyOf(whole, 100));
        SelfUpdate.copy(good, dir.resolve("wynnchayuan-9.9.9.jar"));
        check("半截的、壞的、名實不符的都清掉，不當成新版",
                SelfUpdate.leftover(tmp, "1.0.1_1", running) == null && count(dir) == 0);
        check("沒有 update 資料夾也沒事", SelfUpdate.leftover(tmp.resolve("nowhere"), "1.0.1_1", running) == null);
        check("★ 不知道 Minecraft 版本時不拿 update 裡的檔（headless 沒有版本）",
                GameLine.current().isPresent() || SelfUpdate.leftover(tmp, "1.0.1_1") == null);

        Path neighbour = jar(mods.resolve("wynntils-4.2.8-fabric+MC-1.21.11.jar"), "wynntils", "4.2.8", 100);
        Path legacy = jar(dir.resolve("wynnchayuan-1.2.0.jar"), Loader.FABRIC, "wynnchayuan", "1.2.0", 100);
        check("★ 舊版留下的舊檔名也認得（實際 " + SelfUpdate.leftover(tmp, "1.0.1_1", Loader.FABRIC) + "）",
                legacy.equals(SelfUpdate.leftover(tmp, "1.0.1_1", Loader.FABRIC)));
        Path named = jar(SelfUpdate.holding(tmp, "1.2.0", Loader.FABRIC), Loader.FABRIC, "wynnchayuan", "1.2.0", 100);
        Path picked = SelfUpdate.leftover(tmp, "1.0.1_1", Loader.FABRIC);
        check("★ 同一版兩種檔名只留一顆，留帶 fabric 的（實際 " + picked + "）",
                named.equals(picked) && count(dir) == 1);
        Path unlabelled = jar(dir.resolve("wynnchayuan-fabric-1.2.0.jar"), Loader.FABRIC, "wynnchayuan", "1.2.0", 100);
        picked = SelfUpdate.leftover(tmp, "1.0.1_1", Loader.FABRIC);
        check("★ 同一版沒標 MC 版本的舊檔名清掉，留帶 +mc 的（實際 " + picked + "）",
                named.equals(picked) && !Files.exists(unlabelled) && count(dir) == 1);
        Files.delete(named);
        unlabelled = jar(dir.resolve("wynnchayuan-fabric-1.2.0.jar"), Loader.FABRIC, "wynnchayuan", "1.2.0", 100);
        picked = SelfUpdate.leftover(tmp, "1.0.1_1", Loader.FABRIC);
        check("★ 只剩沒標 MC 版本的舊檔名也認得（實際 " + picked + "）", unlabelled.equals(picked));
        Files.delete(unlabelled);
        named = jar(SelfUpdate.holding(tmp, "1.2.0", Loader.FABRIC), Loader.FABRIC, "wynnchayuan", "1.2.0", 100);
        Path newer = jar(dir.resolve("wynnchayuan-1.3.0.jar"), Loader.FABRIC, "wynnchayuan", "1.3.0", 100);
        picked = SelfUpdate.leftover(tmp, "1.0.1_1", Loader.FABRIC);
        check("★ 兩版都在的話留新的那一版（實際 " + picked + "）", newer.equals(picked) && count(dir) == 1);
        Path neoLeft = jar(SelfUpdate.holding(tmp, "1.3.0", Loader.NEOFORGE), Loader.NEOFORGE, "wynnchayuan", "1.3.0", 100);
        picked = SelfUpdate.leftover(tmp, "1.0.1_1", Loader.NEOFORGE);
        check("★ NeoForge 只認自己那一顆，Fabric 的清掉（實際 " + picked + "）",
                neoLeft.equals(picked) && count(dir) == 1);
        check("★ 清 update 的時候 mods 裡的東西一個都不碰",
                Files.exists(neighbour) && Files.exists(old) && count(mods) == 2);

        Path renamed = jar(mods.resolve("wynnchayuan-fabric-1.1.0.jar"), Loader.FABRIC, "wynnchayuan", "1.1.0", 100);
        Path freshNamed = SelfUpdate.holding(tmp, "1.3.0", Loader.FABRIC);
        jar(freshNamed, Loader.FABRIC, "wynnchayuan", "1.3.0", 3000);
        check("新檔名的舊檔也套用得了", SelfUpdate.apply(freshNamed, renamed));
        check("★ 套用後檔名不變、mods 裡還是三個檔（我們兩顆是測試放的，各自原地換）",
                SelfUpdate.isRelease(renamed, "1.3.0", Loader.FABRIC) && count(mods) == 3
                        && Files.exists(neighbour) && !Files.exists(mods.resolve("wynnchayuan-fabric-1.3.0.jar")));

        gameLines(tmp.resolve("lines"));

        SelfUpdate.reset();
        check("一開始是 IDLE、沒有進度、沒有目標", SelfUpdate.state() == SelfUpdate.State.IDLE
                && SelfUpdate.percent() == -1 && SelfUpdate.target() == null);
        long before = count(mods);
        SelfUpdate.applyPending();
        check("沒下載過的話，關遊戲時什麼都不動", SelfUpdate.isRelease(old, "1.2.0") && count(mods) == before);
        SelfUpdate.start("1.0/../../evil");
        check("★ 怪版本號根本不會開始下載", SelfUpdate.state() == SelfUpdate.State.IDLE);

        if (failures > 0) {
            System.out.println(failures + " 項沒過");
            System.exit(1);
        }
        System.out.println("全部通過");
    }

    private static void gameLines(Path dir) throws Exception {
        check("★ 版本線跟建置時的版本層一致（" + Game.get().line() + "）",
                GameLine.current().equals(Optional.of(Game.get().line())));
        String modern = SelfUpdate.assetUrl(Loader.FABRIC, "26.4", "1.0.10");
        check("★ 26.4 下載帶 +mc26.4 的那一顆（實際 " + modern + "）",
                modern.equals("https://github.com/LyuChaCha/WynnChaYuan/releases/download/"
                        + "v1.0.10/wynnchayuan-fabric-1.0.10+mc26.4.jar"));
        check("★ 1.21.11 也帶版本線", SelfUpdate.assetUrl(Loader.FABRIC, GameLine.LEGACY, "1.0.12")
                .equals(SelfUpdate.assetUrl(Loader.FABRIC, "1.0.12"))
                && SelfUpdate.assetUrl(Loader.FABRIC, "1.0.12").endsWith("/wynnchayuan-fabric-1.0.12+mc1.21.11.jar")
                && SelfUpdate.assetUrl(Loader.NEOFORGE, GameLine.LEGACY, "1.0.12")
                .endsWith("/wynnchayuan-neoforge-1.0.12+mc1.21.11.jar"));
        check("★ 帶版本線的檔名也認得版本號",
                Loader.versionOf("wynnchayuan-fabric-1.0.10+mc26.4.jar").orElse("").equals("1.0.10"));
        check("暫存檔名帶版本線",
                SelfUpdate.holding(dir, "1.2.0", Loader.FABRIC, "26.4").getFileName().toString()
                        .equals("wynnchayuan-fabric-1.2.0+mc26.4.jar")
                        && SelfUpdate.holding(dir, "1.2.0", Loader.FABRIC, GameLine.LEGACY).getFileName().toString()
                        .equals("wynnchayuan-fabric-1.2.0+mc1.21.11.jar"));

        Path modernJar = lined(dir.resolve("modern.jar"), "1.2.0", "\"~26.4\"");
        Path legacyJar = lined(dir.resolve("legacy.jar"), "1.2.0", "\"~1.21.11\"");
        Path anyJar = lined(dir.resolve("any.jar"), "1.2.0", null);
        check("★ 26.4 只收 26.4 的 jar", SelfUpdate.isRelease(modernJar, "1.2.0", Loader.FABRIC, "26.4")
                && !SelfUpdate.isRelease(legacyJar, "1.2.0", Loader.FABRIC, "26.4"));
        check("★ 1.21.11 只收 1.21.11 的 jar", SelfUpdate.isRelease(legacyJar, "1.2.0", Loader.FABRIC, GameLine.LEGACY)
                && !SelfUpdate.isRelease(modernJar, "1.2.0", Loader.FABRIC, GameLine.LEGACY));
        check("★ 沒寫 Minecraft 版本的 jar 不收", !SelfUpdate.isRelease(anyJar, "1.2.0", Loader.FABRIC, "26.4")
                && !SelfUpdate.isRelease(anyJar, "1.2.0", Loader.FABRIC, GameLine.LEGACY));
        check("★ 1.21.1 不會被當成 1.21.11", !GameLine.accepts("\"~1.21.11\"", "1.21.1")
                && GameLine.accepts("[\">=26.4\", \"<26.5\"]", "26.4"));

        Path update = dir.resolve("cfg").resolve("update");
        Files.createDirectories(update);
        lined(update.resolve("wynnchayuan-fabric-1.3.0.jar"), "1.3.0", "\"~1.21.11\"");
        Path kept = lined(SelfUpdate.holding(dir.resolve("cfg"), "1.3.0", Loader.FABRIC, "26.4"), "1.3.0", "\"~26.4\"");
        Path picked = SelfUpdate.leftover(dir.resolve("cfg"), "1.0.10", Loader.FABRIC, "26.4");
        check("★ 26.4 啟動時，update 裡 1.21.11 的 jar 丟掉、不會拿去套用（實際 " + picked + "）",
                kept.equals(picked) && count(update) == 1);
    }

    private static Path lined(Path path, String version, String minecraft) throws Exception {
        Files.createDirectories(path.getParent());
        try (OutputStream out = Files.newOutputStream(path);
             ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry(Loader.FABRIC.descriptor()));
            String depends = minecraft == null ? "" : ",\"depends\":{\"minecraft\":" + minecraft + "}";
            zip.write(("{\"schemaVersion\":1,\"id\":\"wynnchayuan\",\"version\":\"" + version + "\"" + depends + "}")
                    .getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return path;
    }

    private static Path jar(Path path, String id, String version, int padding) throws Exception {
        return jar(path, Platform.get().loader(), id, version, padding);
    }

    private static Path jar(Path path, Loader loader, String id, String version, int padding) throws Exception {
        Files.createDirectories(path.getParent());
        try (OutputStream out = Files.newOutputStream(path);
             ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry(loader.descriptor()));
            String descriptor = switch (loader) {
                case FABRIC -> "{\"schemaVersion\":1,\"id\":\"" + id + "\",\"version\":\"" + version
                        + "\",\"depends\":{\"minecraft\":\"~" + Game.get().line() + "\"}}";
                case NEOFORGE -> "modLoader = \"javafml\"\n\n[[mods]]\nmodId = \"" + id + "\"\nversion = \""
                        + version + "\"\n\n[[dependencies." + id + "]]\nmodId = \"minecraft\"\nversionRange = \"[" + Game.get().line() + "]\"\n";
            };
            zip.write(descriptor.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("padding.bin"));
            byte[] filler = new byte[padding];
            new java.util.Random(padding).nextBytes(filler);
            zip.write(filler);
            zip.closeEntry();
        }
        return path;
    }

    private static long count(Path dir) throws Exception {
        try (var files = Files.list(dir)) {
            return files.count();
        }
    }

}
