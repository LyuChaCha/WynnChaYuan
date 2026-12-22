package com.wynnchayuan.font;

import com.mojang.blaze3d.font.GlyphInfo;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;

@FunctionalInterface
interface GlyphSheet {

    BakedGlyph stitch(GlyphInfo info, GlyphPixels pixels);
}
