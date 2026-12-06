package com.wynnchayuan.client;

final class KeyHold {

    private final KeyLatch latch = new KeyLatch();
    private boolean down = false;
    private Object screen;

    boolean down() {
        return down;
    }

    boolean press(Object screen, boolean typing) {
        if (typing || down || !latch.press()) {
            return false;
        }
        down = true;
        this.screen = screen;
        return true;
    }

    boolean settle(boolean held, boolean focused, Object screen, boolean typing) {
        latch.settle(held);
        if (!down || (held && focused && !typing && screen == this.screen)) {
            return false;
        }
        down = false;
        this.screen = null;
        return true;
    }
}
