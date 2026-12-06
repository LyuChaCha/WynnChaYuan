package com.wynnchayuan.render;

public final class PanelsHidden {

    private static volatile boolean hidden = false;

    private PanelsHidden() {}

    public static boolean hidden() {
        return hidden;
    }

    public static void hide() {
        hidden = true;
    }

    public static void show() {
        hidden = false;
    }
}
