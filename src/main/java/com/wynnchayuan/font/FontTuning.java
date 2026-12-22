package com.wynnchayuan.font;

public record FontTuning(double size, double offset) {

    public static final FontTuning AUTO = new FontTuning(0, 0);

    public FontTuning {
        size = size <= 0 || !Double.isFinite(size) ? 0 : FontFit.clampSize(Math.round(size * 2) / 2.0);
        offset = Math.round(FontFit.clampOffset(offset) * 2) / 2.0;
    }

    public boolean autoSize() {
        return size <= 0;
    }

    public boolean isAuto() {
        return autoSize() && offset == 0;
    }

    public double sizeOr(double auto) {
        return autoSize() ? auto : size;
    }

    public FontTuning withSize(double value) {
        return new FontTuning(value, offset);
    }

    public FontTuning withOffset(double value) {
        return new FontTuning(size, value);
    }
}
