package com.wynnchayuan.font;

import com.mojang.blaze3d.font.GlyphInfo;
import com.wynnchayuan.translate.ErrorDebug;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.network.chat.Style;

final class GlyphCache {

    private final GlyphRaster raster;
    private final float dy;
    private final GlyphSheet sheet;
    private final Int2ObjectMap<Ready> ready = new Int2ObjectOpenHashMap<>();
    private final IntSet refused = new IntOpenHashSet();
    private int uploads;

    GlyphCache(GlyphRaster raster, float dy, GlyphSheet sheet) {
        this.raster = raster;
        this.dy = dy;
        this.sheet = sheet;
    }

    GlyphRaster raster() {
        return raster;
    }

    BakedGlyph glyph(int cp) {
        synchronized (this) {
            Ready known = ready.get(cp);
            if (known != null) {
                return known;
            }
            if (refused.contains(cp)) {
                return null;
            }
        }
        return draw(cp);
    }

    boolean prepare(int cp) {
        synchronized (this) {
            if (ready.containsKey(cp) || refused.contains(cp)) {
                return false;
            }
        }
        return draw(cp) != null;
    }

    boolean upload(int cp) {
        Ready glyph;
        synchronized (this) {
            glyph = ready.get(cp);
        }
        return glyph != null && glyph.bake() != null;
    }

    synchronized int prepared() {
        return ready.size();
    }

    synchronized int uploads() {
        return uploads;
    }

    private Ready draw(int cp) {
        GlyphPixels pixels = raster.render(cp);
        synchronized (this) {
            Ready known = ready.get(cp);
            if (known != null) {
                return known;
            }
            if (pixels == null) {
                refused.add(cp);
                return null;
            }
            Ready made = new Ready(pixels.lowered(dy));
            ready.put(cp, made);
            return made;
        }
    }

    private final class Ready implements BakedGlyph {

        private final GlyphPixels pixels;
        private final GlyphInfo info;
        private BakedGlyph baked;
        private boolean tried;

        Ready(GlyphPixels pixels) {
            this.pixels = pixels;
            float advance = pixels.advance();
            this.info = () -> advance;
        }

        @Override
        public GlyphInfo info() {
            return info;
        }

        @Override
        public TextRenderable.Styled createGlyph(float x, float y, int colour, int shadowColour, Style style,
                                                 float boldOffset, float shadowOffset) {
            BakedGlyph done = bake();
            return done == null ? null : done.createGlyph(x, y, colour, shadowColour, style, boldOffset, shadowOffset);
        }

        BakedGlyph bake() {
            synchronized (GlyphCache.this) {
                if (!tried) {
                    tried = true;
                    if (!pixels.blank()) {
                        try {
                            baked = sheet.stitch(info, pixels);
                            uploads++;
                        } catch (RuntimeException e) {
                            ErrorDebug.note("GlyphCache#bake", null, e);
                        }
                    }
                }
                return baked;
            }
        }
    }
}
