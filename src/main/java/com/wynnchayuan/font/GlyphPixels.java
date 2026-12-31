package com.wynnchayuan.font;

public record GlyphPixels(int width, int height, float oversample, float left, float top, float advance,
                          byte[] pixels) {

    // 再上去的透明度是 shader 的記號：253 會撐成全螢幕轉場、254 會挖掉那一點
    static final int HIGHEST_PARTIAL_ALPHA = 249;

    public boolean blank() {
        return width <= 0 || height <= 0;
    }

    // Wynncraft 的漸層只畫在彩色字表上；灰階字表還會把筆畫邊緣多壓暗一次
    public byte[] rgba() {
        byte[] out = new byte[pixels.length * 4];
        for (int i = 0; i < pixels.length; i++) {
            int alpha = pixels[i] & 0xFF;
            if (alpha == 0) {
                continue;
            }
            int at = i * 4;
            out[at] = (byte) 0xFF;
            out[at + 1] = (byte) 0xFF;
            out[at + 2] = (byte) 0xFF;
            out[at + 3] = (byte) (alpha > HIGHEST_PARTIAL_ALPHA ? 0xFF : alpha);
        }
        return out;
    }

    GlyphPixels lowered(float dy) {
        return dy == 0 ? this : new GlyphPixels(width, height, oversample, left, top - dy, advance, pixels);
    }
}
