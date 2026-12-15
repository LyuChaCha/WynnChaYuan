package com.wynnchayuan.platform;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.function.Consumer;

public interface ScreenHooks {

    @FunctionalInterface
    interface Render {
        void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partial);
    }

    @FunctionalInterface
    interface MouseButton {
        boolean allow(MouseButtonEvent event);
    }

    @FunctionalInterface
    interface MouseDrag {
        boolean allow(MouseButtonEvent event, double dragX, double dragY);
    }

    @FunctionalInterface
    interface MouseScroll {
        boolean allow(double mouseX, double mouseY, double horizontal, double vertical);
    }

    @FunctionalInterface
    interface Key {
        boolean allow(KeyEvent event);
    }

    void afterRender(Render render);

    void afterTick(Runnable tick);

    void allowMouseClick(MouseButton click);

    void allowMouseDrag(MouseDrag drag);

    void allowMouseRelease(MouseButton release);

    void allowMouseScroll(MouseScroll scroll);

    void allowKeyPress(Key key);

    void beforeKeyPress(Consumer<KeyEvent> key);

    void afterKeyPress(Consumer<KeyEvent> key);

    void onRemove(Runnable removed);
}
