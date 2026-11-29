package com.wynnchayuan.fabric;

import com.wynnchayuan.platform.ScreenHooks;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;

import java.util.function.Consumer;

record FabricScreenHooks(Screen screen) implements ScreenHooks {

    @Override
    public void afterRender(Render render) {
        ScreenEvents.afterRender(screen).register((s, g, mouseX, mouseY, partial) -> render.render(g, mouseX, mouseY, partial));
    }

    @Override
    public void afterTick(Runnable tick) {
        ScreenEvents.afterTick(screen).register(s -> tick.run());
    }

    @Override
    public void allowMouseClick(MouseButton click) {
        ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> click.allow(event));
    }

    @Override
    public void allowMouseDrag(MouseDrag drag) {
        ScreenMouseEvents.allowMouseDrag(screen).register((s, event, dx, dy) -> drag.allow(event, dx, dy));
    }

    @Override
    public void allowMouseRelease(MouseButton release) {
        ScreenMouseEvents.allowMouseRelease(screen).register((s, event) -> release.allow(event));
    }

    @Override
    public void allowMouseScroll(MouseScroll scroll) {
        ScreenMouseEvents.allowMouseScroll(screen).register((s, x, y, h, v) -> scroll.allow(x, y, h, v));
    }

    @Override
    public void allowKeyPress(Key key) {
        ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> key.allow(event));
    }

    @Override
    public void beforeKeyPress(Consumer<KeyEvent> key) {
        ScreenKeyboardEvents.beforeKeyPress(screen).register((s, event) -> key.accept(event));
    }

    @Override
    public void afterKeyPress(Consumer<KeyEvent> key) {
        ScreenKeyboardEvents.afterKeyPress(screen).register((s, event) -> key.accept(event));
    }

    @Override
    public void onRemove(Runnable removed) {
        ScreenEvents.remove(screen).register(s -> removed.run());
    }
}
