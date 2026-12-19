package com.wynnchayuan.font;

import com.mojang.blaze3d.font.GlyphBitmap;
import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.UnbakedGlyph;
import com.wynnchayuan.game.Game;
import com.wynnchayuan.translate.ErrorDebug;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.GlyphStitcher;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.util.RandomSource;

final class GlyphLane {

    private final GlyphProvider provider;
    private final GlyphStitcher stitcher;
    private final float dy;
    private final IntSet takeover;
    private final Int2ObjectMap<BakedGlyph> baked = new Int2ObjectOpenHashMap<>();
    private final IntSet refused = new IntOpenHashSet();

    GlyphLane(GlyphProvider provider, GlyphStitcher stitcher, float dy, IntSet takeover) {
        this.provider = provider;
        this.stitcher = stitcher;
        this.dy = dy;
        this.takeover = takeover;
    }

    int size() {
        return takeover.size();
    }

    GlyphSource over(GlyphSource base) {
        return new Swapped(base);
    }

    private BakedGlyph glyph(int codepoint, GlyphSource base) {
        if (!takeover.contains(codepoint)) {
            return base.getGlyph(codepoint);
        }
        synchronized (this) {
            BakedGlyph done = baked.get(codepoint);
            if (done != null) {
                return done;
            }
            if (refused.contains(codepoint)) {
                return base.getGlyph(codepoint);
            }
            BakedGlyph made = bake(codepoint);
            if (made == null) {
                refused.add(codepoint);
                return base.getGlyph(codepoint);
            }
            baked.put(codepoint, made);
            return made;
        }
    }

    private BakedGlyph bake(int codepoint) {
        try {
            UnbakedGlyph unbaked = provider.getGlyph(codepoint);
            if (unbaked == null) {
                return null;
            }
            Sheet sheet = new Sheet();
            BakedGlyph made = unbaked.bake(sheet);
            return sheet.failed ? null : made;
        } catch (RuntimeException e) {
            ErrorDebug.note("GlyphLane#bake", Integer.toHexString(codepoint), e);
            return null;
        }
    }

    private final class Sheet implements UnbakedGlyph.Stitcher {

        boolean failed;

        @Override
        public BakedGlyph stitch(GlyphInfo info, GlyphBitmap bitmap) {
            BakedGlyph made = stitcher.stitch(info, Game.get().lowered(bitmap, dy));
            if (made == null) {
                failed = true;
            }
            return made;
        }

        @Override
        public BakedGlyph getMissing() {
            failed = true;
            return null;
        }
    }

    private final class Swapped implements GlyphSource {

        private final GlyphSource base;

        Swapped(GlyphSource base) {
            this.base = base;
        }

        @Override
        public BakedGlyph getGlyph(int codepoint) {
            return glyph(codepoint, base);
        }

        @Override
        public BakedGlyph getRandomGlyph(RandomSource random, int width) {
            return base.getRandomGlyph(random, width);
        }
    }
}
