package com.wynnchayuan.font;

import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.util.RandomSource;

import java.util.List;
import java.util.Optional;

final class GlyphLane {

    record Layer(GlyphCache cache, IntSet takes) {}

    private final List<Layer> layers;

    GlyphLane(List<Layer> layers) {
        this.layers = List.copyOf(layers);
    }

    List<Layer> layers() {
        return layers;
    }

    Optional<GlyphCache> cacheFor(int codepoint) {
        for (Layer layer : layers) {
            if (layer.takes().contains(codepoint)) {
                return Optional.of(layer.cache());
            }
        }
        return Optional.empty();
    }

    GlyphSource over(GlyphSource base) {
        return new Swapped(base);
    }

    private BakedGlyph glyph(int codepoint, GlyphSource base) {
        for (Layer layer : layers) {
            if (layer.takes().contains(codepoint)) {
                BakedGlyph ours = layer.cache().glyph(codepoint);
                return ours != null ? ours : base.getGlyph(codepoint);
            }
        }
        return base.getGlyph(codepoint);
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
