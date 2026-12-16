package com.wynnchayuan.neoforge;

import com.wynnchayuan.mc.McGfx;
import com.wynnchayuan.platform.ScreenHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

final class NeoForgeScreens {

    private static final Map<Screen, Hooks> HOOKS = new WeakHashMap<>();
    private static final List<Consumer<Screen>> AFTER_INIT = new CopyOnWriteArrayList<>();

    private NeoForgeScreens() {}

    static void wire(IEventBus bus) {
        bus.addListener(ScreenEvent.Init.Pre.class, event -> forget(event.getScreen()));
        bus.addListener(ScreenEvent.Init.Post.class, event -> AFTER_INIT.forEach(action -> action.accept(event.getScreen())));
        bus.addListener(ScreenEvent.Render.Post.class, event -> {
            Hooks hooks = existing(event.getScreen());
            if (hooks != null) {
                hooks.render.forEach(r -> r.render(new McGfx(event.getGuiGraphics()), event.getMouseX(), event.getMouseY(),
                        event.getPartialTick()));
            }
        });
        bus.addListener(ClientTickEvent.Post.class, event -> {
            Hooks hooks = existing(Minecraft.getInstance().screen);
            if (hooks != null) {
                hooks.tick.forEach(Runnable::run);
            }
        });
        bus.addListener(ScreenEvent.MouseButtonPressed.Pre.class, event -> {
            Hooks hooks = existing(event.getScreen());
            if (hooks != null && hooks.click.stream().anyMatch(h -> !h.allow(event.getMouseButtonEvent()))) {
                event.setCanceled(true);
            }
        });
        bus.addListener(ScreenEvent.MouseDragged.Pre.class, event -> {
            Hooks hooks = existing(event.getScreen());
            if (hooks != null && hooks.drag.stream()
                    .anyMatch(h -> !h.allow(event.getMouseButtonEvent(), event.getDragX(), event.getDragY()))) {
                event.setCanceled(true);
            }
        });
        bus.addListener(ScreenEvent.MouseButtonReleased.Pre.class, event -> {
            Hooks hooks = existing(event.getScreen());
            if (hooks != null && hooks.release.stream().anyMatch(h -> !h.allow(event.getMouseButtonEvent()))) {
                event.setCanceled(true);
            }
        });
        bus.addListener(ScreenEvent.MouseScrolled.Pre.class, event -> {
            Hooks hooks = existing(event.getScreen());
            if (hooks != null && hooks.scroll.stream().anyMatch(h -> !h.allow(event.getMouseX(), event.getMouseY(),
                    event.getScrollDeltaX(), event.getScrollDeltaY()))) {
                event.setCanceled(true);
            }
        });
        bus.addListener(ScreenEvent.KeyPressed.Pre.class, event -> {
            Hooks hooks = existing(event.getScreen());
            if (hooks == null) {
                return;
            }
            if (hooks.keyAllow.stream().anyMatch(h -> !h.allow(event.getKeyEvent()))) {
                event.setCanceled(true);
                return;
            }
            hooks.keyBefore.forEach(h -> h.accept(event.getKeyEvent()));
        });
        bus.addListener(ScreenEvent.KeyPressed.Post.class, event -> {
            Hooks hooks = existing(event.getScreen());
            if (hooks != null) {
                hooks.keyAfter.forEach(h -> h.accept(event.getKeyEvent()));
            }
        });
        bus.addListener(ScreenEvent.Closing.class, event -> {
            Hooks hooks = existing(event.getScreen());
            if (hooks != null) {
                hooks.remove.forEach(Runnable::run);
            }
        });
    }

    static void afterInit(Consumer<Screen> action) {
        AFTER_INIT.add(action);
    }

    static ScreenHooks of(Screen screen) {
        synchronized (HOOKS) {
            return HOOKS.computeIfAbsent(screen, s -> new Hooks());
        }
    }

    private static Hooks existing(Screen screen) {
        if (screen == null) {
            return null;
        }
        synchronized (HOOKS) {
            return HOOKS.get(screen);
        }
    }

    private static void forget(Screen screen) {
        synchronized (HOOKS) {
            HOOKS.remove(screen);
        }
    }

    private static final class Hooks implements ScreenHooks {

        private final List<Render> render = new CopyOnWriteArrayList<>();
        private final List<Runnable> tick = new CopyOnWriteArrayList<>();
        private final List<MouseButton> click = new CopyOnWriteArrayList<>();
        private final List<MouseDrag> drag = new CopyOnWriteArrayList<>();
        private final List<MouseButton> release = new CopyOnWriteArrayList<>();
        private final List<MouseScroll> scroll = new CopyOnWriteArrayList<>();
        private final List<Key> keyAllow = new CopyOnWriteArrayList<>();
        private final List<Consumer<KeyEvent>> keyBefore = new CopyOnWriteArrayList<>();
        private final List<Consumer<KeyEvent>> keyAfter = new CopyOnWriteArrayList<>();
        private final List<Runnable> remove = new CopyOnWriteArrayList<>();

        @Override
        public void afterRender(Render render) {
            this.render.add(render);
        }

        @Override
        public void afterTick(Runnable tick) {
            this.tick.add(tick);
        }

        @Override
        public void allowMouseClick(MouseButton click) {
            this.click.add(click);
        }

        @Override
        public void allowMouseDrag(MouseDrag drag) {
            this.drag.add(drag);
        }

        @Override
        public void allowMouseRelease(MouseButton release) {
            this.release.add(release);
        }

        @Override
        public void allowMouseScroll(MouseScroll scroll) {
            this.scroll.add(scroll);
        }

        @Override
        public void allowKeyPress(Key key) {
            keyAllow.add(key);
        }

        @Override
        public void beforeKeyPress(Consumer<KeyEvent> key) {
            keyBefore.add(key);
        }

        @Override
        public void afterKeyPress(Consumer<KeyEvent> key) {
            keyAfter.add(key);
        }

        @Override
        public void onRemove(Runnable removed) {
            remove.add(removed);
        }
    }
}
