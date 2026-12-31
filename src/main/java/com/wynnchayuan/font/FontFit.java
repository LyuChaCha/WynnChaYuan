package com.wynnchayuan.font;

public record FontFit(int unitsPerEm, int advance, int inkTop, int inkBottom, boolean cjk) {

    public static final double BASELINE = 7.0;

    public static final double LINE_CENTRE = 4.0;

    public static final double LINE_ADVANCE = 9.0;

    public static final double CAP_HEIGHT = 7.0;

    public static final double FUSION_CENTRE_EM = 0.35;

    public static final double MIN_SIZE = 6.0;

    public static final double MAX_SIZE = 16.0;

    public static final double MAX_OFFSET = 4.0;

    public static final FontFit SOURCE_HAN = new FontFit(1000, 1000, 799, -87, true);

    public double autoSize() {
        double size;
        if (cjk && advance > 0) {
            size = LINE_ADVANCE * unitsPerEm / advance;
        } else if (inkTop > 0) {
            size = CAP_HEIGHT * unitsPerEm / inkTop;
        } else {
            size = LINE_ADVANCE;
        }
        return clampSize(Math.round(size * 2) / 2.0);
    }

    public double autoShift(double size, double targetCentre) {
        if (!cjk) {
            return 0;
        }
        double centre = (inkTop + inkBottom) / 2.0;
        return centre * size / unitsPerEm - (BASELINE - targetCentre);
    }

    public static double fusionCentre(double rowSize) {
        return BASELINE - FUSION_CENTRE_EM * rowSize;
    }

    public static double clampSize(double size) {
        if (!Double.isFinite(size)) {
            return LINE_ADVANCE;
        }
        return Math.max(MIN_SIZE, Math.min(MAX_SIZE, size));
    }

    public static double clampOffset(double offset) {
        if (!Double.isFinite(offset)) {
            return 0;
        }
        return Math.max(-MAX_OFFSET, Math.min(MAX_OFFSET, offset));
    }

    // 原版中文字的陰影是半格；對齊實際像素才不會糊
    public static float shadowOffset(int oversample) {
        int grid = Math.max(1, oversample);
        return Math.max(1, grid / 2) / (float) grid;
    }

    public static float snap(double value, int oversample) {
        int grid = Math.max(1, oversample);
        return (float) (Math.round(value * grid) / (double) grid);
    }
}
