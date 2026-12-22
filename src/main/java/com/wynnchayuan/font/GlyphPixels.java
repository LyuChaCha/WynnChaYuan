package com.wynnchayuan.font;

public record GlyphPixels(int width, int height, float oversample, float left, float top, float advance,
                          byte[] pixels) {

    public boolean blank() {
        return width <= 0 || height <= 0;
    }

    GlyphPixels lowered(float dy) {
        return dy == 0 ? this : new GlyphPixels(width, height, oversample, left, top - dy, advance, pixels);
    }
}
