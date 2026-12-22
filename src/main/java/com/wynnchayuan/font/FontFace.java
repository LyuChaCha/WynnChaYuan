package com.wynnchayuan.font;

import net.minecraft.client.gui.font.providers.FreeTypeUtil;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FT_Glyph_Metrics;
import org.lwjgl.util.freetype.FT_GlyphSlot;
import org.lwjgl.util.freetype.FreeType;

import java.nio.ByteBuffer;
import java.util.Set;

final class FontFace {

    static final Set<String> FORMATS = Set.of("TrueType", "CFF");

    private static final int[] CJK_PROBES = {0x570B, 0x4E2D, 0x56FD, 0x3042, 0xAC00};

    static final class Unusable extends Exception {
        final String reason;
        final String detail;

        Unusable(String reason, String detail) {
            super(reason + (detail == null ? "" : ": " + detail));
            this.reason = reason;
            this.detail = detail;
        }
    }

    final byte[] data;
    final String name;
    private final FontFit cjkFit;
    private final FontFit latinFit;
    private final FontFit plain;

    private FontFace(byte[] data, String name, FontFit cjkFit, FontFit latinFit, FontFit plain) {
        this.data = data;
        this.name = name;
        this.cjkFit = cjkFit;
        this.latinFit = latinFit;
        this.plain = plain;
    }

    static FontFace open(byte[] data, String name) throws Unusable {
        if (data == null || data.length < 12) {
            throw new Unusable("empty", null);
        }
        Opened opened = openFace(data);
        try {
            synchronized (FreeTypeUtil.LIBRARY_LOCK) {
                FT_Face face = opened.face;
                int upem = Short.toUnsignedInt(face.units_per_EM());
                if (upem <= 0) {
                    upem = 1000;
                }
                FontFit cjk = null;
                for (int probe : CJK_PROBES) {
                    cjk = glyphFit(face, upem, probe, true);
                    if (cjk != null) {
                        break;
                    }
                }
                FontFit latin = glyphFit(face, upem, 'H', false);
                return new FontFace(data, name, cjk, latin, new FontFit(upem, upem, (int) (upem * 0.7), 0, false));
            }
        } finally {
            opened.close();
        }
    }

    FontFit fit() {
        return cjkFit != null ? cjkFit : latinFit != null ? latinFit : plain;
    }

    FontFit latinFit() {
        return latinFit != null ? latinFit : cjkFit != null ? cjkFit : plain;
    }

    GlyphRaster raster(double size, int oversample) throws Unusable {
        Opened opened = openFace(data);
        try {
            return GlyphRaster.open(opened, size, oversample);
        } catch (RuntimeException e) {
            opened.close();
            throw new Unusable("read", e.getMessage());
        }
    }

    record Opened(ByteBuffer memory, FT_Face face) {
        void close() {
            synchronized (FreeTypeUtil.LIBRARY_LOCK) {
                FreeType.FT_Done_Face(face);
            }
            MemoryUtil.memFree(memory);
        }
    }

    private static Opened openFace(byte[] data) throws Unusable {
        ByteBuffer memory = MemoryUtil.memAlloc(data.length);
        memory.put(data).flip();
        FT_Face face = null;
        try {
            synchronized (FreeTypeUtil.LIBRARY_LOCK) {
                try (MemoryStack stack = MemoryStack.stackPush()) {
                    PointerBuffer out = stack.mallocPointer(1);
                    int err = FreeType.FT_New_Memory_Face(FreeTypeUtil.getLibrary(), memory, 0L, out);
                    if (err != FreeType.FT_Err_Ok) {
                        throw new Unusable("read", "FreeType " + err);
                    }
                    face = FT_Face.create(out.get());
                }
                String format = FreeType.FT_Get_Font_Format(face);
                if (!FORMATS.contains(format)) {
                    throw new Unusable("format", format);
                }
                if (FreeType.FT_Select_Charmap(face, FreeType.FT_ENCODING_UNICODE) != FreeType.FT_Err_Ok) {
                    throw new Unusable("charmap", null);
                }
            }
            return new Opened(memory, face);
        } catch (Unusable | RuntimeException e) {
            synchronized (FreeTypeUtil.LIBRARY_LOCK) {
                if (face != null) {
                    FreeType.FT_Done_Face(face);
                }
            }
            MemoryUtil.memFree(memory);
            if (e instanceof Unusable u) {
                throw u;
            }
            throw new Unusable("read", e.getMessage());
        }
    }

    private static FontFit glyphFit(FT_Face face, int upem, int codepoint, boolean cjk) {
        int index = FreeType.FT_Get_Char_Index(face, codepoint);
        if (index == 0 || FreeType.FT_Load_Glyph(face, index, FreeType.FT_LOAD_NO_SCALE) != FreeType.FT_Err_Ok) {
            return null;
        }
        FT_GlyphSlot slot = face.glyph();
        if (slot == null) {
            return null;
        }
        FT_Glyph_Metrics m = slot.metrics();
        int top = (int) m.horiBearingY();
        int bottom = top - (int) m.height();
        int advance = (int) m.horiAdvance();
        if (top <= bottom || advance <= 0) {
            return null;
        }
        return new FontFit(upem, advance, top, bottom, cjk);
    }
}
