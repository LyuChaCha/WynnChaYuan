package com.wynnchayuan.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.wynnchayuan.platform.Platform;
import com.wynnchayuan.translate.ErrorDebug;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public final class HotKeys {

    private record Hotkey(KeyMapping mapping, Runnable action, KeyLatch latch) {}

    private record Holdkey(KeyMapping mapping, Runnable down, Runnable up, KeyHold hold) {}

    private static final List<Hotkey> KEYS = new CopyOnWriteArrayList<>();
    private static final List<Holdkey> HOLDS = new CopyOnWriteArrayList<>();

    private HotKeys() {}

    public static synchronized void add(KeyMapping mapping, Runnable action) {
        if (mapping == null || action == null) {
            return;
        }
        listenOnce();
        KEYS.add(new Hotkey(mapping, action, new KeyLatch()));
    }

    public static synchronized void hold(KeyMapping mapping, Runnable down, Runnable up) {
        if (mapping == null || down == null || up == null) {
            return;
        }
        listenOnce();
        HOLDS.add(new Holdkey(mapping, down, up, new KeyHold()));
    }

    private static void listenOnce() {
        if (KEYS.isEmpty() && HOLDS.isEmpty()) {
            listenToScreens();
        }
    }

    public static void tick(Minecraft client) {
        for (Hotkey key : KEYS) {
            boolean clicked = false;
            while (key.mapping().consumeClick()) {
                clicked = true;
            }
            if (clicked) {
                fire(key);
            }
            key.latch().settle(held(client, key.mapping()));
        }
        Screen screen = client == null ? null : client.screen;
        boolean typing = screen != null && typing(screen);
        boolean focused = client != null && client.isWindowActive();
        for (Holdkey key : HOLDS) {
            boolean clicked = false;
            while (key.mapping().consumeClick()) {
                clicked = true;
            }
            if (clicked) {
                press(key, screen, typing);
            }
            if (key.hold().settle(held(client, key.mapping()), focused, screen, typing)) {
                run(key.up(), key.mapping());
            }
        }
    }

    private static void listenToScreens() {
        Platform platform = Platform.get();
        platform.afterScreenInit(screen -> {
            // afterKeyPress 只在畫面沒吃鍵時跑，背包與 Wynntils 會吃鍵
            platform.screen(screen).beforeKeyPress(event -> pressed(screen, event));
            platform.screen(screen).afterKeyPress(event -> pressed(screen, event));
        });
    }

    private static void pressed(Screen screen, KeyEvent event) {
        for (Hotkey key : KEYS) {
            try {
                if (key.mapping().matches(event) && !(typing(screen) && printable(event))) {
                    fire(key);
                }
            } catch (Throwable t) {
                ErrorDebug.note("HotKeys#pressed", key.mapping().getName(), t);
            }
        }
        for (Holdkey key : HOLDS) {
            try {
                if (key.mapping().matches(event)) {
                    press(key, screen, typing(screen));
                }
            } catch (Throwable t) {
                ErrorDebug.note("HotKeys#pressed", key.mapping().getName(), t);
            }
        }
    }

    private static void press(Holdkey key, Screen screen, boolean typing) {
        if (key.hold().press(screen, typing)) {
            run(key.down(), key.mapping());
        }
    }

    private static void run(Runnable action, KeyMapping mapping) {
        try {
            action.run();
        } catch (Throwable t) {
            ErrorDebug.note("HotKeys#run", mapping.getName(), t);
        }
    }

    private static void fire(Hotkey key) {
        if (!key.latch().press()) {
            return;
        }
        try {
            key.action().run();
        } catch (Throwable t) {
            ErrorDebug.note("HotKeys#fire", key.mapping().getName(), t);
        }
    }

    private static boolean typing(Screen screen) {
        return screen instanceof ChatScreen
                || screen instanceof AbstractSignEditScreen
                || screen instanceof BookEditScreen
                || screen.getFocused() instanceof EditBox;
    }

    private static boolean printable(KeyEvent event) {
        return event.key() >= 0 && event.key() < GLFW.GLFW_KEY_ESCAPE;
    }

    private static boolean held(Minecraft client, KeyMapping mapping) {
        try {
            InputConstants.Key bound = Platform.get().boundKey(mapping);
            if (client == null || client.getWindow() == null || bound == null || bound.getValue() < 0) {
                return false;
            }
            return switch (bound.getType()) {
                case KEYSYM -> InputConstants.isKeyDown(client.getWindow(), bound.getValue());
                case MOUSE -> GLFW.glfwGetMouseButton(client.getWindow().handle(), bound.getValue())
                        == GLFW.GLFW_PRESS;
                default -> false;
            };
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean hasKey(KeyMapping mapping) {
        if (mapping == null) {
            return false;
        }
        InputConstants.Key key = Platform.get().boundKey(mapping);
        return key != null && key.getValue() != InputConstants.UNKNOWN.getValue();
    }

    public static String keyName(KeyMapping mapping) {
        return mapping == null ? "" : mapping.getTranslatedKeyMessage().getString();
    }

    public static String clash(KeyMapping mapping) {
        if (!hasKey(mapping)) {
            return null;
        }
        InputConstants.Key mine = Platform.get().boundKey(mapping);
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null) {
            return null;
        }
        for (KeyMapping other : mc.options.keyMappings) {
            if (other == mapping) {
                continue;
            }
            InputConstants.Key theirs = Platform.get().boundKey(other);
            if (theirs != null && theirs.getType() == mine.getType()
                    && theirs.getValue() == mine.getValue()) {
                return Component.translatable(other.getName()).getString();
            }
        }
        return null;
    }
}
