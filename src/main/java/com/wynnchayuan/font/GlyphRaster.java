package com.wynnchayuan.font;

import com.wynnchayuan.translate.ErrorDebug;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.ints.IntSets;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.freetype.FT_Bitmap;
import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FT_GlyphSlot;
import org.lwjgl.util.freetype.FT_Outline;
import org.lwjgl.util.freetype.FreeType;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

final class GlyphRaster implements AutoCloseable {

    static final int MAX_PIXELS = 256;

    static final double BOLD_WIDEN_EM = 0.06;

    static final double BOLD_THICKEN_EM = 0.03;

    private static final int LOAD = FreeType.FT_LOAD_RENDER | FreeType.FT_LOAD_NO_BITMAP;

    private static final int OUTLINE = FreeType.FT_LOAD_NO_BITMAP;

    private final FontFace.Opened opened;
    private final float oversample;
    private final int pixelSize;
    private final IntSet supported;
    private final int boldWiden;
    private final int boldThicken;
    private int renders;
    private boolean closed;

    private GlyphRaster(FontFace.Opened opened, double size, int oversample) {
        this.opened = opened;
        this.oversample = oversample;
        this.pixelSize = (int) Math.round(size * oversample);
        this.boldWiden = strength(BOLD_WIDEN_EM);
        this.boldThicken = strength(BOLD_THICKEN_EM);
        FT_Face face = opened.face();
        FreeType.FT_Set_Pixel_Sizes(face, pixelSize, pixelSize);
        IntSet found = new IntOpenHashSet();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer index = stack.mallocInt(1);
            long cp = FreeType.FT_Get_First_Char(face, index);
            while (index.get(0) != 0) {
                found.add((int) cp);
                cp = FreeType.FT_Get_Next_Char(face, cp, index);
            }
        }
        this.supported = IntSets.unmodifiable(found);
    }

    static GlyphRaster open(FontFace.Opened opened, double size, int oversample) {
        return new GlyphRaster(opened, size, oversample);
    }

    IntSet supported() {
        return supported;
    }

    int pixelSize() {
        return pixelSize;
    }

    synchronized int renders() {
        return renders;
    }

    float boldAdvance() {
        return boldWiden / 64f / oversample;
    }

    int strength(double em) {
        return Math.max(1, (int) Math.round(pixelSize * em * 64));
    }

    GlyphPixels render(int cp) {
        return render(cp, 0, 0);
    }

    GlyphPixels renderBold(int cp) {
        return render(cp, boldWiden, boldThicken);
    }

    synchronized GlyphPixels render(int cp, int widen, int thicken) {
        if (closed || !supported.contains(cp)) {
            return null;
        }
        try {
            FT_Face face = opened.face();
            int index = FreeType.FT_Get_Char_Index(face, cp);
            boolean plain = widen == 0 && thicken == 0;
            if (index == 0 || FreeType.FT_Load_Glyph(face, index, plain ? LOAD : OUTLINE) != FreeType.FT_Err_Ok) {
                return null;
            }
            FT_GlyphSlot slot = face.glyph();
            if (slot == null || !plain && !embolden(slot, widen, thicken)) {
                return null;
            }
            renders++;
            return pixels(slot, widen);
        } catch (RuntimeException e) {
            ErrorDebug.note("GlyphRaster#render", Integer.toHexString(cp), e);
            return null;
        }
    }

    private static boolean embolden(FT_GlyphSlot slot, int widen, int thicken) {
        if (slot.format() != FreeType.FT_GLYPH_FORMAT_OUTLINE) {
            return false;
        }
        FT_Outline outline = slot.outline();
        if (FreeType.FT_Outline_EmboldenXY(outline, widen, thicken) != FreeType.FT_Err_Ok) {
            return false;
        }
        FreeType.FT_Outline_Translate(outline, widen / 2, 0);
        return FreeType.FT_Render_Glyph(slot, FreeType.FT_RENDER_MODE_NORMAL) == FreeType.FT_Err_Ok;
    }

    private GlyphPixels pixels(FT_GlyphSlot slot, int widen) {
        FT_Bitmap bitmap = slot.bitmap();
        int width = bitmap.width();
        int rows = bitmap.rows();
        float advance = (slot.advance().x() + widen) / 64f / oversample;
        float left = slot.bitmap_left() / oversample;
        float top = slot.bitmap_top() / oversample;
        if (width <= 0 || rows <= 0) {
            return new GlyphPixels(0, 0, oversample, left, top, advance, new byte[0]);
        }
        if (bitmap.pixel_mode() != FreeType.FT_PIXEL_MODE_GRAY || width > MAX_PIXELS || rows > MAX_PIXELS) {
            return null;
        }
        int pitch = Math.abs(bitmap.pitch());
        ByteBuffer source = bitmap.buffer(pitch * rows);
        if (source == null) {
            return null;
        }
        byte[] pixels = new byte[width * rows];
        for (int row = 0; row < rows; row++) {
            int from = bitmap.pitch() >= 0 ? row * pitch : (rows - 1 - row) * pitch;
            source.get(from, pixels, row * width, width);
        }
        return new GlyphPixels(width, rows, oversample, left, top, advance, pixels);
    }

    @Override
    public synchronized void close() {
        if (!closed) {
            closed = true;
            opened.close();
        }
    }
}
