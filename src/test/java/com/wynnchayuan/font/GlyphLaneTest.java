package com.wynnchayuan.font;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.font.GlyphProvider;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.network.chat.Style;
import net.minecraft.util.RandomSource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

import static com.wynnchayuan.Check.check;
import static com.wynnchayuan.Check.failures;

public final class GlyphLaneTest {

    private static final Path TEXT = Path.of("src/main/resources/assets/wynnchayuan/font/text");
    private static final Path FONTS = Path.of("src/main/resources/assets/wynnchayuan/font");
    private static final Path ZH_TW = Path.of("src/main/resources/assets/wynnchayuan/translations/zh_tw");

    private static int stitched;
    private static int fallbacks;
    private static int drawnColour;
    private static int drawnShadow;
    private static boolean drawnItalic;

    private static final BakedGlyph BASE = new BakedGlyph() {
        @Override
        public GlyphInfo info() {
            return () -> 6;
        }

        @Override
        public TextRenderable.Styled createGlyph(float x, float y, int colour, int shadowColour, Style style,
                                                 float boldOffset, float shadowOffset) {
            return null;
        }
    };

    private static final GlyphSheet SHEET = (info, pixels) -> {
        stitched++;
        return new BakedGlyph() {
            @Override
            public GlyphInfo info() {
                return info;
            }

            @Override
            public TextRenderable.Styled createGlyph(float x, float y, int colour, int shadowColour, Style style,
                                                     float boldOffset, float shadowOffset) {
                drawnColour = colour;
                drawnShadow = shadowColour;
                drawnItalic = style.isItalic();
                return null;
            }
        };
    };

    private static final GlyphSource BASE_SOURCE = new GlyphSource() {
        @Override
        public BakedGlyph getGlyph(int codepoint) {
            fallbacks++;
            return BASE;
        }

        @Override
        public BakedGlyph getRandomGlyph(RandomSource random, int width) {
            return BASE;
        }
    };

    private GlyphLaneTest() {}

    public static void main(String[] args) throws Exception {
        System.out.println("=== 中英字型分流與預熱 ===");
        FontFace tc = face(TEXT.resolve("wcy-han-sans-tc.ttf"));
        FontFace latin = face(FONTS.resolve("ui/latin.ttf"));
        FontFace fusion = face(FONTS.resolve("fusion_pixel_10px_zh_hant.ttf"));
        GlyphProvider ascii = provider(IntStream.rangeClosed(0x20, 0x7E).toArray());
        GlyphProvider unifont = provider(IntStream.rangeClosed(0x4E00, 0x9FFF).toArray());
        List<GlyphProvider> chain = List.of(ascii, unifont);

        split(tc, latin, chain, unifont);
        fallback(fusion, latin, chain, unifont);
        follow(tc, fusion, chain, unifont);
        fits(tc, latin);
        shaderColours(tc);
        sheetPixels(tc);
        warmup(tc, chain, unifont);

        System.out.println(failures == 0 ? "GlyphLane: 全部通過" : "GlyphLane: " + failures + " 項失敗");
        System.exit(failures == 0 ? 0 : 1);
    }

    private static void split(FontFace tc, FontFace latin, List<GlyphProvider> chain, GlyphProvider unifont)
            throws Exception {
        GlyphCache cjk = new GlyphCache(tc.raster(9, 2), 0, SHEET);
        GlyphCache en = new GlyphCache(latin.raster(latin.latinFit().autoSize(), 2), 0, SHEET);
        int[] counts = new int[2];
        GlyphLane lane = FontSwap.composeDefault(cjk, en, true, chain, p -> p == unifont, counts);
        String line = "Lv. 105 戰士 Warrior";
        StringBuilder wrong = new StringBuilder();
        line.codePoints().forEach(cp -> {
            Optional<GlyphCache> at = lane.cacheFor(cp);
            boolean ok = cp == ' ' ? at.isEmpty()
                    : CjkText.swappable(cp) ? at.orElse(null) == cjk
                    : at.orElse(null) == en;
            if (!ok) {
                wrong.appendCodePoint(cp);
            }
        });
        check("「" + line + "」英數走英文字型、戰士走中文字型、空白照原版（錯的：" + wrong + "）", wrong.isEmpty());
        check("中文字型算到中日韓字、英文字型算到英文字（" + counts[0] + "／" + counts[1] + "）",
                counts[0] > 3000 && counts[1] > 90);

        fallbacks = 0;
        GlyphSource source = lane.over(BASE_SOURCE);
        source.getGlyph(' ');
        source.getGlyph(0xE001);
        check("空白與私用區圖示交回原本的字", fallbacks == 2);
        check("英文字的字寬來自英文字型（不是原版的 6）", source.getGlyph('W').info().getAdvance() != 6);
    }

    private static void fallback(FontFace fusion, FontFace latin, List<GlyphProvider> chain, GlyphProvider unifont)
            throws Exception {
        GlyphCache cjk = new GlyphCache(fusion.raster(10, 1), 0, SHEET);
        GlyphCache en = new GlyphCache(latin.raster(9, 1), 0, SHEET);
        GlyphLane lane = FontSwap.composeDefault(cjk, en, true, chain, p -> p == unifont, new int[2]);
        IntSet fusionHas = cjk.raster().supported();
        IntSet latinHas = en.raster().supported();
        int onlyFusion = IntStream.range(0, 0x2100).filter(CjkText::latin)
                .filter(cp -> fusionHas.contains(cp) && !latinHas.contains(cp)).findFirst().orElse(-1);
        int nobody = IntStream.range(0, 0x2100).filter(CjkText::latin)
                .filter(cp -> !fusionHas.contains(cp) && !latinHas.contains(cp)).findFirst().orElse(-1);
        check(String.format(Locale.ROOT, "英文字型缺 U+%04X、中文字型有：退回中文字型", onlyFusion),
                onlyFusion >= 0 && lane.cacheFor(onlyFusion).orElse(null) == cjk);
        check(String.format(Locale.ROOT, "兩套都沒有 U+%04X：退回原版", nobody),
                nobody >= 0 && lane.cacheFor(nobody).isEmpty());
        check("兩套都有的英文字用英文字型", lane.cacheFor('A').orElse(null) == en);
        check("兩套都有的漢字用中文字型", lane.cacheFor('國').orElse(null) == cjk);
    }

    private static void follow(FontFace tc, FontFace fusion, List<GlyphProvider> chain, GlyphProvider unifont)
            throws Exception {
        int[] counts = new int[2];
        GlyphCache bundled = new GlyphCache(tc.raster(9, 2), 0, SHEET);
        GlyphLane lane = FontSwap.composeDefault(bundled, null, true, chain, p -> p == unifont, counts);
        check("預設（思源黑體＋跟隨中文字型）英文字照舊是原版，跟上一版一樣",
                counts[1] == 0 && lane.cacheFor('A').isEmpty() && lane.cacheFor('國').isPresent());

        GlyphCache pixel = new GlyphCache(fusion.raster(10, 1), 0, SHEET);
        GlyphLane follow = FontSwap.composeDefault(pixel, null, true, chain, p -> p == unifont, counts);
        check("跟隨中文字型：中文字型有的英文字一起換", follow.cacheFor('A').orElse(null) == pixel && counts[1] > 90);
        GlyphLane vanilla = FontSwap.composeDefault(pixel, null, false, chain, p -> p == unifont, counts);
        check("英文字型選原版：英文一律不換", vanilla.cacheFor('A').isEmpty() && counts[1] == 0
                && vanilla.cacheFor('國').isPresent());
    }

    private static void fits(FontFace tc, FontFace latin) {
        double cap = latin.latinFit().inkTop() * latin.latinFit().autoSize() / latin.latinFit().unitsPerEm();
        check(String.format(Locale.ROOT, "英文字型自動大小讓大寫 H 跟原版一樣 7 px 高（%.2f）", cap),
                Math.abs(cap - FontFit.CAP_HEIGHT) < 0.3);
        check("英文字型不自動上下位移（基線跟原版一樣）",
                latin.latinFit().autoShift(latin.latinFit().autoSize(), FontFit.LINE_CENTRE) == 0);
        check("中文字型的自動大小照舊看漢字寬", tc.fit().cjk() && tc.fit().autoSize() == 9.0);
    }

    private static void shaderColours(FontFace tc) throws Exception {
        BakedGlyph glyph = new GlyphCache(tc.raster(9, 2), 0, SHEET).glyph('國');
        glyph.createGlyph(0, 0, 0xFF00F000, 0xFF003C00, Style.EMPTY, 0, 0.5f);
        check("漸層的記號色原樣交給 shader", drawnColour == 0xFF00F000 && drawnShadow == 0xFF003C00 && !drawnItalic);
        glyph.createGlyph(0, 0, 0x8000F020, 0x80003C08, Style.EMPTY, 0, 0.5f);
        check("會讓字飄走的斜體記號換成原本的顏色加斜體",
                drawnColour == 0x80C6C6C6 && drawnShadow == 0x80313131 && drawnItalic);
        glyph.createGlyph(0, 0, 0xFF00F01C, 0, Style.EMPTY, 0, 0.5f);
        check("沒有陰影的斜體不會多出陰影", drawnColour == 0xFF55FFFF && drawnShadow == 0);
    }

    private static void sheetPixels(FontFace tc) throws Exception {
        byte[] every = new byte[256];
        for (int i = 0; i < every.length; i++) {
            every[i] = (byte) i;
        }
        byte[] rgba = new GlyphPixels(16, 16, 2, 0, 0, 9, every).rgba();
        boolean white = true;
        boolean kept = true;
        boolean marker = false;
        for (int i = 0; i < every.length; i++) {
            int alpha = rgba[i * 4 + 3] & 0xFF;
            int colour = i == 0 ? 0 : 0xFF;
            for (int c = 0; c < 3; c++) {
                white &= (rgba[i * 4 + c] & 0xFF) == colour;
            }
            kept &= alpha == (i > GlyphPixels.HIGHEST_PARTIAL_ALPHA ? 0xFF : i);
            marker |= alpha == 253 || alpha == 254;
        }
        check("字表是白色配透明度，空白處全空", white && kept);
        check("不會撞到 shader 的透明度記號（253 全螢幕、254 挖洞）", !marker);
        check("陰影跟原版中文字一樣半格，而且落在實際像素上", FontFit.shadowOffset(1) == 1f
                && FontFit.shadowOffset(2) == 0.5f && FontFit.shadowOffset(3) == 1 / 3f
                && FontFit.shadowOffset(4) == 0.5f);
        check("字真的帶著那個陰影距離",
                new GlyphCache(tc.raster(9, 2), 0, SHEET).glyph('國').info().getShadowOffset() == 0.5f);
    }

    private static void warmup(FontFace tc, List<GlyphProvider> chain, GlyphProvider unifont) throws Exception {
        String inventory = inventoryText();
        int[] distinct = inventory.codePoints().filter(CjkText::swappable).distinct().toArray();

        GlyphCache cold = new GlyphCache(tc.raster(9, 3), 0, SHEET);
        GlyphLane coldLane = FontSwap.composeDefault(cold, null, true, chain, p -> p == unifont, new int[2]);
        GlyphSource coldSource = coldLane.over(BASE_SOURCE);
        stitched = 0;
        long t0 = System.nanoTime();
        measure(coldSource, inventory);
        long measured = System.nanoTime() - t0;
        check("只量字寬（排版、換行）不會把字貼上貼圖", stitched == 0);
        int firstRaster = cold.raster().renders();
        check("第一次開：每個沒見過的字畫一次（" + distinct.length + " 個字畫了 " + firstRaster + " 次）",
                firstRaster == distinct.length);
        draw(coldSource, inventory);
        int firstUploads = stitched;
        check("第一次畫出來才貼上貼圖（" + firstUploads + " 個）", firstUploads > 0 && firstUploads <= distinct.length);
        long t1 = System.nanoTime();
        measure(coldSource, inventory);
        draw(coldSource, inventory);
        long again = System.nanoTime() - t1;
        check("第二次開：不再畫任何字、也不再貼任何字", cold.raster().renders() == firstRaster && stitched == firstUploads);

        GlyphCache warm = new GlyphCache(tc.raster(9, 3), 0, SHEET);
        GlyphLane warmLane = FontSwap.composeDefault(warm, null, true, chain, p -> p == unifont, new int[2]);
        FontWarmup warmup = new FontWarmup(warmLane, FontWarmup.order(BundledFont.Region.TC));
        long t2 = System.nanoTime();
        warmup.prepareAll();
        long background = System.nanoTime() - t2;
        int frames = 0;
        int busiest = 0;
        stitched = 0;
        while (!warmup.finished() && frames < 10_000) {
            busiest = Math.max(busiest, warmup.frame());
            frames++;
        }
        check("每格畫面最多貼 " + FontWarmup.PER_FRAME + " 個字（最多一格貼了 " + busiest + " 個）",
                busiest <= FontWarmup.PER_FRAME);
        int preUploads = stitched;
        int warmRaster = warm.raster().renders();
        int[] order = FontWarmup.order(BundledFont.Region.TC);
        IntSet listed = new IntOpenHashSet(order);
        int outside = (int) IntStream.of(distinct).filter(cp -> !listed.contains(cp)).count();
        IntSet eager = new IntOpenHashSet(IntStream.of(order).filter(cp -> warmLane.cacheFor(cp).isPresent())
                .limit(FontWarmup.uploadLimit(warm.raster().pixelSize())).toArray());
        int notEager = (int) IntStream.of(distinct).filter(cp -> !eager.contains(cp)).count();
        long t3 = System.nanoTime();
        measure(warmLane.over(BASE_SOURCE), inventory);
        draw(warmLane.over(BASE_SOURCE), inventory);
        long warmOpen = System.nanoTime() - t3;
        int lateRaster = warm.raster().renders() - warmRaster;
        int lateUploads = stitched - preUploads;
        check("預熱過後開背包：字表裡的字一個都不用現場畫（現場畫了 " + lateRaster + " 個，字表外的有 " + outside + " 個）",
                lateRaster == outside);
        check("預熱過後開背包：先貼好的字不用現場貼（現場貼了 " + lateUploads + " 個，沒先貼的有 " + notEager + " 個）",
                lateUploads <= notEager);
        check("預熱在背景畫好的字比背包用到的多（" + warmRaster + " 個）", warmRaster > distinct.length);
        check("預熱分好幾格畫面貼完（" + frames + " 格）", frames > 1);

        System.out.printf(Locale.ROOT,
                "  [INFO] 背包範例 %d 個不同的中日韓字；第一次量字寬 %.2f ms、第二次開 %.2f ms；"
                        + "預熱：背景畫 %d 字 %.1f ms、分 %d 格畫面貼 %d 字；預熱後開 %.2f ms%n",
                distinct.length, measured / 1e6, again / 1e6, warmRaster, background / 1e6, frames, preUploads,
                warmOpen / 1e6);
        check("預熱的上限：介面 4 倍時背景畫的字不超過記憶體預算",
                FontWarmup.rasterLimit(36) * 36L * 36L <= FontWarmup.RASTER_BUDGET);
        check("預熱的上限：一開始最多先貼 " + FontWarmup.ATLAS_PAGES + " 頁貼圖",
                FontWarmup.uploadLimit(36) <= FontWarmup.ATLAS_PAGES * 49);
    }

    private static void measure(GlyphSource source, String text) {
        text.codePoints().forEach(cp -> source.getGlyph(cp).info().getAdvance(false));
    }

    private static void draw(GlyphSource source, String text) {
        text.codePoints().forEach(cp -> source.getGlyph(cp).createGlyph(0, 0, -1, 0, Style.EMPTY, 1, 1));
    }

    private static String inventoryText() throws Exception {
        StringBuilder out = new StringBuilder();
        for (String file : List.of("gear-armour.json", "gear-weapon.json", "gear-accessory.json", "ingredient.json")) {
            JsonObject root = JsonParser.parseString(Files.readString(ZH_TW.resolve(file), StandardCharsets.UTF_8))
                    .getAsJsonObject();
            int taken = 0;
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("entries").entrySet()) {
                JsonElement dst = e.getValue().getAsJsonObject().get("dst");
                if (dst != null && dst.isJsonPrimitive() && !dst.getAsString().isEmpty() && taken++ < 12) {
                    out.append(dst.getAsString()).append('\n');
                }
            }
        }
        JsonObject labels = JsonParser.parseString(Files.readString(ZH_TW.resolve("ui-labels.json"),
                StandardCharsets.UTF_8)).getAsJsonObject();
        labels.entrySet().stream().filter(e -> !e.getKey().startsWith("_") && e.getValue().isJsonPrimitive())
                .limit(80).forEach(e -> out.append(e.getValue().getAsString()).append(' '));
        return out.toString();
    }

    private static FontFace face(Path file) throws Exception {
        return FontFace.open(Files.readAllBytes(file), file.getFileName().toString());
    }

    private static GlyphProvider provider(int... cps) {
        IntSet have = new IntOpenHashSet(cps);
        return () -> have;
    }
}
