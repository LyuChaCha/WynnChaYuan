package com.wynnchayuan.font;

import com.wynnchayuan.translate.ErrorDebug;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.ints.IntSets;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.freetype.FT_Bitmap;
import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FT_GlyphSlot;
import org.lwjgl.util.freetype.FreeType;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

final class GlyphRaster implements AutoCloseable {

    static final int MAX_PIXELS = 256;

    private static final int LOAD = FreeType.FT_LOAD_RENDER | FreeType.FT_LOAD_NO_BITMAP;

    private final FontFace.Opened opened;
    private final float oversample;
    private final int pixelSize;
    private final IntSet supported;
    private int renders;
    private boolean closed;

    private GlyphRaster(FontFace.Opened opened, double size, int oversample) {
        this.opened = opened;
        this.oversample = oversample;
        this.pixelSize = (int) Math.round(size * oversample);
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

    synchronized GlyphPixels render(int cp) {
        if (closed || !supported.contains(cp)) {
            return null;
        }
        try {
            FT_Face face = opened.face();
            int index = FreeType.FT_Get_Char_Index(face, cp);
            if (index == 0 || FreeType.FT_Load_Glyph(face, index, LOAD) != FreeType.FT_Err_Ok) {
                return null;
            }
            renders++;
            FT_GlyphSlot slot = face.glyph();
            if (slot == null) {
                return null;
            }
            FT_Bitmap bitmap = slot.bitmap();
            int width = bitmap.width();
            int rows = bitmap.rows();
            float advance = slot.advance().x() / 64f / oversample;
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
        } catch (RuntimeException e) {
            ErrorDebug.note("GlyphRaster#render", Integer.toHexString(cp), e);
            return null;
        }
    }

    @Override
    public synchronized void close() {
        if (!closed) {
            closed = true;
            opened.close();
        }
    }
}
