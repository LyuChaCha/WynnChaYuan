package com.wynnchayuan.font;

import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.font.GlyphProvider;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.network.chat.Style;
import net.minecraft.util.RandomSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

import static com.wynnchayuan.Check.check;
import static com.wynnchayuan.Check.failures;

public final class GlyphBoldTest {

    private static final Path FONTS = Path.of("src/main/resources/assets/wynnchayuan/font");

    private record Drawn(GlyphPixels pixels, float x, float y, Style style, float boldOffset, float shadowOffset) {}

    private static final List<Drawn> DRAWN = new ArrayList<>();

    private static final GlyphSheet SHEET = (info, pixels) -> new BakedGlyph() {
        @Override
        public GlyphInfo info() {
            return info;
        }

        @Override
        public TextRenderable.Styled createGlyph(float x, float y, int colour, int shadowColour, Style style,
                                                 float boldOffset, float shadowOffset) {
            DRAWN.add(new Drawn(pixels, x, y, style, boldOffset, shadowOffset));
            return null;
        }
    };

    private static final BakedGlyph VANILLA = new BakedGlyph() {
        @Override
        public GlyphInfo info() {
            return () -> 6;
        }

        @Override
        public TextRenderable.Styled createGlyph(float x, float y, int colour, int shadowColour, Style style,
                                                 float boldOffset, float shadowOffset) {
            DRAWN.add(new Drawn(null, x, y, style, boldOffset, shadowOffset));
            return null;
        }
    };

    private static final GlyphSource VANILLA_SOURCE = new GlyphSource() {
        @Override
        public BakedGlyph getGlyph(int codepoint) {
            return VANILLA;
        }

        @Override
        public BakedGlyph getRandomGlyph(RandomSource random, int width) {
            return VANILLA;
        }
    };

    private GlyphBoldTest() {}

    public static void main(String[] args) throws Exception {
        System.out.println("=== 譯文字型的粗體 ===");
        FontFace tc = face(FONTS.resolve("text/wcy-han-sans-tc.ttf"));
        FontFace latin = face(FONTS.resolve("ui/latin.ttf"));
        for (int scale : new int[]{1, 2, 3}) {
            heavier("思源黑體", tc, tc.fit().autoSize(), '資', scale);
            heavier("英文字型", latin, latin.latinFit().autoSize(), 'W', scale);
        }
        plain(tc);
        vanilla(tc);
        System.out.println(failures == 0 ? "GlyphBold: 全部通過" : "GlyphBold: " + failures + " 項失敗");
        System.exit(failures == 0 ? 0 : 1);
    }

    private static void heavier(String name, FontFace face, double size, int cp, int scale) throws Exception {
        String at = String.format(Locale.ROOT, "%s「%s」倍率 %d：", name, Character.toString(cp), scale);
        GlyphCache cache = new GlyphCache(face.raster(size, scale), 0.5f, SHEET);
        BakedGlyph glyph = cache.glyph(cp);
        GlyphInfo info = glyph.info();
        float boldOffset = info.getBoldOffset();
        check(at + "粗體多出的字寬比原版的 1 格小（" + boldOffset + "）", boldOffset > 0 && boldOffset < 1);

        DRAWN.clear();
        glyph.createGlyph(10, 20, -1, 0, Style.EMPTY, 0, 1);
        glyph.createGlyph(10, 20, -1, 0, Style.EMPTY.withBold(true), boldOffset, 1);
        check(at + "一般與粗體各畫一次", DRAWN.size() == 2);
        if (DRAWN.size() != 2) {
            return;
        }
        Drawn regular = DRAWN.get(0);
        Drawn bold = DRAWN.get(1);
        check(at + "粗體換成加粗的字形、只畫一次（不再往右疊一份）",
                !bold.style().isBold() && bold.boldOffset() == 0 && bold.pixels() != regular.pixels());
        check(at + "粗體的位置與陰影偏移照原本傳進來的",
                bold.x() == 10 && bold.y() == 20 && bold.shadowOffset() == 1);
        check(at + "加粗的字墨水比較多（" + ink(regular.pixels()) + " → " + ink(bold.pixels()) + "）",
                ink(bold.pixels()) > ink(regular.pixels()) * 1.1);
        float grow = bold.pixels().advance() - regular.pixels().advance();
        check(at + "加粗字形的字寬＝一般字寬＋粗體偏移", Math.abs(grow - boldOffset) < 1e-4);
        float px = 1f / scale;
        check(at + "加粗往右長，左邊界沒有往左跑", bold.pixels().left() >= regular.pixels().left() - px);
        check(at + "上下位移跟一般字一樣（沒有歪掉）",
                Math.abs(bold.pixels().top() - regular.pixels().top()) <= px + 1e-3);

        int renders = cache.raster().renders();
        DRAWN.clear();
        glyph.createGlyph(0, 0, -1, 0, Style.EMPTY.withBold(true), boldOffset, 1);
        check(at + "第二次畫粗體不再點陣化", cache.raster().renders() == renders && cache.heavyPrepared() == 1);
    }

    private static void plain(FontFace tc) throws Exception {
        GlyphCache cache = new GlyphCache(tc.raster(9, 2), 0, SHEET);
        String text = "交易市場價格資訊";
        DRAWN.clear();
        text.codePoints().forEach(cp -> cache.glyph(cp).createGlyph(0, 0, -1, 0, Style.EMPTY.withItalic(true), 0, 1));
        check("非粗體：不會多畫加粗字形", cache.heavyPrepared() == 0 && cache.raster().renders() == text.length());
        check("非粗體：樣式與參數原樣交出去",
                DRAWN.size() == text.length() && DRAWN.stream().allMatch(d -> d.style().isItalic()
                        && !d.style().isBold() && d.boldOffset() == 0 && d.shadowOffset() == 1));
        DRAWN.clear();
        cache.glyph('格').createGlyph(0, 0, -1, 0, Style.EMPTY.withBold(true).withItalic(true), 0.5f, 1);
        check("粗斜體：保留斜體、拿掉粗體", DRAWN.size() == 1 && DRAWN.get(0).style().isItalic()
                && !DRAWN.get(0).style().isBold());
    }

    private static void vanilla(FontFace tc) throws Exception {
        GlyphProvider ascii = provider(IntStream.rangeClosed(0x20, 0x7E).toArray());
        GlyphProvider unifont = provider(IntStream.rangeClosed(0x4E00, 0x9FFF).toArray());
        List<GlyphProvider> chain = List.of(ascii, unifont);
        GlyphCache cjk = new GlyphCache(tc.raster(9, 2), 0, SHEET);
        GlyphLane lane = FontSwap.composeDefault(cjk, null, false, chain, p -> p == unifont, new int[2]);
        GlyphSource source = lane.over(VANILLA_SOURCE);
        check("英文字型選原版：英文字還是原版那個字形", source.getGlyph('A') == VANILLA);
        DRAWN.clear();
        source.getGlyph('A').createGlyph(0, 0, -1, 0, Style.EMPTY.withBold(true), 1, 1);
        check("原版字形的粗體照原版畫（樣式與偏移 1 都沒動）", DRAWN.size() == 1 && DRAWN.get(0).style().isBold()
                && DRAWN.get(0).boldOffset() == 1);
        GlyphLane none = FontSwap.composeDefault(null, null, false, chain, p -> p == unifont, new int[2]);
        GlyphSource off = none.over(VANILLA_SOURCE);
        check("字型選 Minecraft：中英文都交回原版", off.getGlyph('國') == VANILLA && off.getGlyph('A') == VANILLA);
    }

    private static long ink(GlyphPixels p) {
        long sum = 0;
        for (byte b : p.pixels()) {
            sum += b & 0xFF;
        }
        return sum;
    }

    private static FontFace face(Path file) throws Exception {
        return FontFace.open(Files.readAllBytes(file), file.getFileName().toString());
    }

    private static GlyphProvider provider(int... cps) {
        IntSet have = new IntOpenHashSet(cps);
        return () -> have;
    }
}
