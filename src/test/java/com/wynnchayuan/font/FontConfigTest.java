package com.wynnchayuan.font;

import com.wynnchayuan.ModConfig;

import java.nio.file.Files;
import java.nio.file.Path;

import static com.wynnchayuan.Check.check;
import static com.wynnchayuan.Check.failures;

public final class FontConfigTest {

    private FontConfigTest() {}

    public static void main(String[] args) throws Exception {
        System.out.println("=== 字型設定存讀 ===");
        Path file = Files.createTempDirectory("wcy-font-config").resolve("config.json");
        ModConfig config = new ModConfig(file);
        check("預設用 Minecraft 原本的字", config.textFont().isEmpty());
        check("預設對話框也跟著換", config.textFontPaired());
        check("沒調過的字型拿到自動", config.fontTuning(FontCatalog.SOURCE_HAN).isAuto());

        config.setTextFont(FontCatalog.SOURCE_HAN);
        config.setFontTuningLive(FontCatalog.SOURCE_HAN, new FontTuning(10, 1));
        config.setFontTuningLive("file:A.ttf", new FontTuning(8, -0.5));
        config.setFontTuningLive("file:B.ttf", new FontTuning(12, 0));
        config.setFontTuningLive("file:B.ttf", FontTuning.AUTO);
        config.setFontTuningLive("", new FontTuning(12, 0));
        config.toggleTextFontPaired();
        config.saveIfDirty();

        ModConfig again = new ModConfig(file);
        check("選的字型存得住", FontCatalog.SOURCE_HAN.equals(again.textFont()));
        check("每個字型各存各的大小與位移",
                again.fontTuning(FontCatalog.SOURCE_HAN).equals(new FontTuning(10, 1))
                        && again.fontTuning("file:A.ttf").equals(new FontTuning(8, -0.5)));
        check("調回自動的就不留", again.fontTuning("file:B.ttf").isAuto()
                && !Files.readString(file).contains("B.ttf"));
        check("Minecraft 預設不存調整", !Files.readString(file).contains("\"\": {"));
        check("對話框開關存得住", !again.textFontPaired());

        again.setTextFont("  file:A.ttf  ");
        check("選字型時去掉前後空白", "file:A.ttf".equals(again.textFont()));
        again.setTextFont(null);
        check("null 退回預設", again.textFont().isEmpty());

        System.out.println(failures == 0 ? "FontConfig: 全部通過" : "FontConfig: " + failures + " 項失敗");
        System.exit(failures == 0 ? 0 : 1);
    }
}
