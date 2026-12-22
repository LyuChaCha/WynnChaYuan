package com.wynnchayuan.font;

import com.mojang.blaze3d.font.GlyphProvider;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;

import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static com.wynnchayuan.Check.check;
import static com.wynnchayuan.Check.failures;

public final class FontFitTest {

    private static final double UNIFONT_TOP = 0;
    private static final double UNIFONT_BOTTOM = 8;

    private FontFitTest() {}

    public static void main(String[] args) throws Exception {
        System.out.println("=== 字型大小與位置 ===");
        sourceHan();
        otherFonts();
        tuning();
        ranges();
        takeover();
        latinTakeover();
        pairedRows();
        System.out.println(failures == 0 ? "FontFit: 全部通過" : "FontFit: " + failures + " 項失敗");
        System.exit(failures == 0 ? 0 : 1);
    }

    private static void sourceHan() {
        FontFit fit = FontFit.SOURCE_HAN;
        double size = fit.autoSize();
        check("思源黑體預設 9 px：漢字一格 9 px，跟原版 unifont 一樣寬（" + size + "）", size == 9.0);
        double shift = fit.autoShift(size, FontFit.LINE_CENTRE);
        double top = FontFit.BASELINE - fit.inkTop() * size / fit.unitsPerEm() + shift;
        double bottom = FontFit.BASELINE - fit.inkBottom() * size / fit.unitsPerEm() + shift;
        check(String.format("「國」的墨跡落在原版字的 0..8 之間（%.2f..%.2f）", top, bottom),
                Math.abs(top - UNIFONT_TOP) < 0.25 && Math.abs(bottom - UNIFONT_BOTTOM) < 0.25);
        check("字高跟原版差不到半格（" + String.format("%.2f", bottom - top) + "）",
                Math.abs((bottom - top) - (UNIFONT_BOTTOM - UNIFONT_TOP)) < 0.5);
        check("介面 2 倍時位移貼齊半格", FontFit.snap(shift, 2) * 2 == Math.rint(FontFit.snap(shift, 2) * 2));
        check("介面 3 倍時位移貼齊三分之一格", Math.abs(FontFit.snap(0.2, 3) - 1 / 3.0) < 1e-6);

        double row = 10;
        double scaled = size * row / FontFit.LINE_ADVANCE;
        double dShift = fit.autoShift(scaled, FontFit.fusionCentre(row));
        double dTop = FontFit.BASELINE - fit.inkTop() * scaled / fit.unitsPerEm() + dShift;
        double dBottom = FontFit.BASELINE - fit.inkBottom() * scaled / fit.unitsPerEm() + dShift;
        double fTop = FontFit.BASELINE - 0.8 * row;
        double fBottom = FontFit.BASELINE + 0.1 * row;
        check(String.format("對話列：思源黑體 10 px 跟 Fusion Pixel 置中對齊（%.2f..%.2f 對 %.2f..%.2f）",
                dTop, dBottom, fTop, fBottom), Math.abs((dTop + dBottom) - (fTop + fBottom)) < 0.05);
    }

    private static void otherFonts() {
        FontFit squat = new FontFit(2048, 2048, 1700, -300, true);
        check("em 不是 1000 的字型照樣算出 9 px", squat.autoSize() == 9.0);
        FontFit narrow = new FontFit(1000, 900, 800, -100, true);
        check("漢字比一格窄的字型放大到一格 9 px（" + narrow.autoSize() + "）", narrow.autoSize() == 10.0);
        FontFit latin = new FontFit(1000, 600, 700, 0, false);
        check("只有拉丁字的字型照大寫高度 7 px 算", latin.autoSize() == 10.0);
        check("拉丁字型不自動位移", latin.autoShift(10, FontFit.LINE_CENTRE) == 0);
        FontFit huge = new FontFit(1000, 100, 80, -10, true);
        check("離譜的字型也夾在上限內", huge.autoSize() == FontFit.MAX_SIZE);
    }

    private static void tuning() {
        check("沒調過就是自動", FontTuning.AUTO.isAuto() && FontTuning.AUTO.autoSize());
        FontTuning t = new FontTuning(10.3, 0.74);
        check("大小以半格為單位", t.size() == 10.5);
        check("位移以半格為單位", t.offset() == 0.5);
        check("太小夾到下限", new FontTuning(1, 0).size() == FontFit.MIN_SIZE);
        check("太大夾到上限", new FontTuning(99, 0).size() == FontFit.MAX_SIZE);
        check("位移夾在 ±4", new FontTuning(0, -9).offset() == -FontFit.MAX_OFFSET);
        check("NaN 當作自動", new FontTuning(Double.NaN, Double.NaN).isAuto());
        check("自動大小時拿推算值", t.withSize(0).sizeOr(9.0) == 9.0 && t.sizeOr(9.0) == 10.5);
    }

    private static void ranges() {
        check("漢字換", CjkText.swappable('國'));
        check("假名換", CjkText.swappable('あ') && CjkText.swappable('カ'));
        check("韓文換", CjkText.swappable('한'));
        check("中文標點換", CjkText.swappable('，') && CjkText.swappable('「') && CjkText.swappable('。'));
        check("英文、數字不換", !CjkText.swappable('A') && !CjkText.swappable('7'));
        check("俄文、泰文不換", !CjkText.swappable('Ж') && !CjkText.swappable('ก'));
        check("省略號與引號不換（寬度會變）", !CjkText.swappable('…') && !CjkText.swappable('“'));
        check("Wynncraft 的私用區圖示不換", !CjkText.swappable(0xE000) && !CjkText.swappable(0xF8FF));
        check("拉丁、越南、西里爾、泰文、一般標點整段都不換",
                java.util.stream.IntStream.concat(java.util.stream.IntStream.range(0, 0x1100),
                        java.util.stream.IntStream.range(0x1200, 0x2E80)).noneMatch(CjkText::swappable));
        check("私用區整段都不換",
                java.util.stream.IntStream.rangeClosed(0xE000, 0xF8FF).noneMatch(CjkText::swappable));
    }

    private static void takeover() {
        IntSet ours = set('國', '中', '０', 'A', '…', 0xE001);
        GlyphProvider pack = provider('０', 0xE001);
        GlyphProvider ascii = provider('A');
        GlyphProvider unifont = provider('國', '０', 'A', '…');
        IntSet takes = FontSwap.takeover(ours, List.of(pack, ascii, unifont), p -> p == unifont);
        check("原版 unifont 畫的漢字換掉", takes.contains('國'));
        check("沒人畫的漢字也換（本來是方框）", takes.contains('中'));
        check("資源包挪用的全形數字不碰", !takes.contains('０'));
        check("英文與私用區不碰", !takes.contains('A') && !takes.contains(0xE001));
        check("省略號不碰", !takes.contains('…'));

        GlyphProvider fusion = provider('國');
        GlyphProvider row = provider('A', '國');
        IntSet dialogue = FontSwap.takeover(set('國'), List.of(row, fusion), p -> p == fusion);
        check("對話列先被 Wynncraft 自己的字畫走的字不換", dialogue.isEmpty());
    }

    private static void latinTakeover() {
        check("英文、數字、半形標點歸英文字型", CjkText.latin('A') && CjkText.latin('7') && CjkText.latin('.')
                && CjkText.latin('('));
        check("拉丁擴充、越南、希臘、西里爾歸英文字型", CjkText.latin('é') && CjkText.latin('ệ')
                && CjkText.latin('α') && CjkText.latin('Ж'));
        check("省略號與彎引號歸英文字型", CjkText.latin('…') && CjkText.latin('“'));
        check("空白、不換行空白、軟連字號不換", !CjkText.latin(' ') && !CjkText.latin(0xA0) && !CjkText.latin(0xAD));
        check("中日韓與全形標點不歸英文字型",
                "國あ한，「。０Ａ".codePoints().noneMatch(CjkText::latin));
        check("兩邊不重疊", java.util.stream.IntStream.range(0, 0x40000)
                .noneMatch(cp -> CjkText.latin(cp) && CjkText.swappable(cp)));
        check("私用區圖示、泰文不歸英文字型", !CjkText.latin(0xE001) && !CjkText.latin('ก'));

        GlyphProvider fade = provider(0xC1);
        GlyphProvider money = provider(0xB2, 0xBD);
        GlyphProvider ascii = provider('A', 'a', '0', 'L', 'v', '.', 0xC1, 0xC9);
        GlyphProvider accented = provider(0xE9, 0xE8, 0x1EC7);
        GlyphProvider cyrillic = provider(0x416, 0x3B1, 0x2014, 0x2026);
        GlyphProvider unifont = provider('國', 0x1E9E);
        List<GlyphProvider> chain = List.of(fade, money, ascii, accented, cyrillic, unifont);
        IntSet ours = set('A', 'L', 'v', '.', 0xC1, 0xC9, 0xE9, 0x416, 0x2026, 0xB2, 0x1E9E, 0x1EFA, '國', 0xE001);
        IntSet takes = FontSwap.latinTakeover(ours, chain, p -> p == unifont);
        check("原版字頁上的英文字換掉", takes.contains('A') && takes.contains('L') && takes.contains('.'));
        check("重音字頁、西里爾字頁也算原版字頁", takes.contains(0xE9) && takes.contains(0x416) && takes.contains(0x2026));
        check("Wynncraft 挪去當黑幕的 Á 不碰（被別的字頁先畫走）", !takes.contains(0xC1));
        check("挪去當貨幣的 ² 不碰", !takes.contains(0xB2));
        check("同一頁上沒被挪用的 É 照換", takes.contains(0xC9));
        check("unifont 才有的字換、沒人畫的字也換", takes.contains(0x1E9E) && takes.contains(0x1EFA));
        check("漢字與私用區不歸英文這條", !takes.contains('國') && !takes.contains(0xE001));
    }

    private static void pairedRows() throws Exception {
        Path body = Path.of("src/main/resources/assets/wynnchayuan/font/dialogue/zh_tw/body_0.json");
        try (Reader in = Files.newBufferedReader(body, StandardCharsets.UTF_8)) {
            Optional<CjkText.PairedRow> row = CjkText.pairedRow(in);
            check("對話第一列讀到 Fusion 10 px、位移 -27", row.isPresent()
                    && row.get().size() == 10 && row.get().shiftY() == -27);
        }
        Path selector = Path.of("src/main/resources/assets/wynnchayuan/font/actionbar/zh_tw/selector_bottom.json");
        if (Files.isRegularFile(selector)) {
            try (Reader in = Files.newBufferedReader(selector, StandardCharsets.UTF_8)) {
                check("/class 提示列讀到位移 55", CjkText.pairedRow(in).map(r -> r.shiftY() == 55).orElse(false));
            }
        }
        check("沒有 ttf 的字型定義不算配對列",
                CjkText.pairedRow(new StringReader("{\"providers\":[{\"type\":\"bitmap\",\"file\":\"x\"}]}")).isEmpty());
        check("壞掉的 JSON 不丟例外", CjkText.pairedRow(new StringReader("{oops")).isEmpty());
    }

    private static IntSet set(int... cps) {
        IntSet out = new IntOpenHashSet();
        for (int cp : cps) {
            out.add(cp);
        }
        return out;
    }

    private static GlyphProvider provider(int... cps) {
        IntSet have = set(cps);
        return () -> have;
    }
}
