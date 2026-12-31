package com.wynnchayuan.font;

import java.util.OptionalInt;

// Wynncraft 的斜體是這幾個顏色叫 shader 把字左移「圖集 v 座標 × 64」，非第一列的字會散開
public final class ShaderSlant {

    private ShaderSlant() {}

    public static OptionalInt plain(int rgb) {
        int r = rgb >> 16 & 0xFF;
        int g = rgb >> 8 & 0xFF;
        int b = rgb & 0xFF;
        if (g == 235 && b == 52) {
            return OptionalInt.of(0xFFFFFF);
        }
        if (r < 4 && g >= 240 && g < 244) {
            if (b >= 28 && b < 32) {
                return OptionalInt.of(0x55FFFF);
            }
            if (b >= 32 && b < 36) {
                return OptionalInt.of(0xC6C6C6);
            }
        }
        return OptionalInt.empty();
    }
}
