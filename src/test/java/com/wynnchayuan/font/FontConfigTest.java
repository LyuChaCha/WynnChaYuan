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
        check("預設用思源黑體", FontCatalog.SOURCE_HAN.equals(config.textFont()));
        check("預設對話框也跟著換", config.textFontPaired());
        check("沒調過的字型拿到自動", config.fontTuning(FontCatalog.SOURCE_HAN).isAuto());
        check("英文字型預設跟隨中文字型", FontCatalog.FOLLOW.equals(config.latinFont()));

        config.setTextFont(FontCatalog.MINECRAFT);
        check("選 Minecraft 原版字型記得住", FontCatalog.MINECRAFT.equals(config.textFont()));
        config.setTextFont(FontCatalog.SOURCE_HAN);
        config.setFontTuningLive(FontCatalog.SOURCE_HAN, new FontTuning(10, 1));
        config.setFontTuningLive("file:A.ttf", new FontTuning(8, -0.5));
        config.setFontTuningLive("file:B.ttf", new FontTuning(12, 0));
        config.setFontTuningLive("file:B.ttf", FontTuning.AUTO);
        config.setFontTuningLive("", new FontTuning(12, 0));
        config.setFontTuningLive(FontCatalog.MINECRAFT, new FontTuning(12, 0));
        config.setLatinFont(" file:Latin.ttf ");
        config.setFontTuningLive(FontCatalog.latinKey("file:Latin.ttf"), new FontTuning(8, 0.5));
        config.setFontTuningLive("file:Latin.ttf", new FontTuning(14, 0));
        config.toggleTextFontPaired();
        config.saveIfDirty();

        ModConfig again = new ModConfig(file);
        check("選的字型存得住", FontCatalog.SOURCE_HAN.equals(again.textFont()));
        check("每個字型各存各的大小與位移",
                again.fontTuning(FontCatalog.SOURCE_HAN).equals(new FontTuning(10, 1))
                        && again.fontTuning("file:A.ttf").equals(new FontTuning(8, -0.5)));
        check("調回自動的就不留", again.fontTuning("file:B.ttf").isAuto()
                && !Files.readString(file).contains("B.ttf"));
        check("Minecraft 原版字型不存調整", !Files.readString(file).contains("\"\": {")
                && !Files.readString(file).contains("\"minecraft\": {"));
        check("對話框開關存得住", !again.textFontPaired());
        check("英文字型存得住（去掉前後空白）", "file:Latin.ttf".equals(again.latinFont()));
        check("同一個檔案當英文字型與中文字型各調各的",
                again.fontTuning(FontCatalog.latinKey("file:Latin.ttf")).equals(new FontTuning(8, 0.5))
                        && again.fontTuning("file:Latin.ttf").equals(new FontTuning(14, 0)));
        again.setLatinFont(FontCatalog.MINECRAFT);
        check("英文字型選原版記得住", FontCatalog.MINECRAFT.equals(new ModConfig(file).latinFont()));
        again.setLatinFont("");
        check("英文字型空白退回跟隨", FontCatalog.FOLLOW.equals(again.latinFont()));
        again.setLatinFont(FontCatalog.SOURCE_HAN);
        check("內附思源黑體沒有英文字，當英文字型等於跟隨", FontCatalog.FOLLOW.equals(again.latinFont()));

        again.setTextFont("  file:A.ttf  ");
        check("選字型時去掉前後空白", "file:A.ttf".equals(again.textFont()));
        again.setTextFont(null);
        check("null 退回預設", FontCatalog.DEFAULT.equals(again.textFont()));
        again.setTextFont("   ");
        check("空白退回預設", FontCatalog.DEFAULT.equals(again.textFont()));

        again.setTextFont(FontCatalog.MINECRAFT);
        check("明確選 Minecraft 原版字型，重開還是它", FontCatalog.MINECRAFT.equals(new ModConfig(file).textFont()));

        Path old = Files.createTempDirectory("wcy-font-old").resolve("config.json");
        Files.writeString(old, "{\"panelPosition\": \"left\"}");
        check("沒選過字型的舊設定用思源黑體", FontCatalog.SOURCE_HAN.equals(new ModConfig(old).textFont()));
        check("舊設定升上來英文字型是跟隨中文字型", FontCatalog.FOLLOW.equals(new ModConfig(old).latinFont()));
        Files.writeString(old, "{\"textFont\": \"\"}");
        check("字型欄位是空的也用思源黑體", FontCatalog.SOURCE_HAN.equals(new ModConfig(old).textFont()));
        Files.writeString(old, "{\"textFont\": \"file:Mine.ttf\"}");
        check("選過自己的字型就保留", "file:Mine.ttf".equals(new ModConfig(old).textFont()));

        System.out.println(failures == 0 ? "FontConfig: 全部通過" : "FontConfig: " + failures + " 項失敗");
        System.exit(failures == 0 ? 0 : 1);
    }
}
