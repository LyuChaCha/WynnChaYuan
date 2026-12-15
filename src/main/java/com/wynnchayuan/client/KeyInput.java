package com.wynnchayuan.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.wynnchayuan.client.ui.Surface;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.sdl.SDLMouse;

public final class KeyInput {

    private static final int SCANCODE_MASK = 1 << 30;
    private static final int CTRL_OR_GUI = 0x00C0 | 0x0C00;

    private KeyInput() {}

    public static int surfaceKey(KeyEvent event) {
        int code = event.keycode();
        if (code >= 'a' && code <= 'z') {
            return code - ('a' - 'A');
        }
        if (code >= '0' && code <= '9') {
            return code;
        }
        return switch (event.key()) {
            case InputConstants.KEY_ESCAPE -> Surface.KEY_ESC;
            case InputConstants.KEY_RETURN -> Surface.KEY_ENTER;
            case InputConstants.KEY_NUMPADENTER -> Surface.KEY_KP_ENTER;
            case InputConstants.KEY_BACKSPACE -> Surface.KEY_BACKSPACE;
            case InputConstants.KEY_DELETE -> Surface.KEY_DELETE;
            case InputConstants.KEY_RIGHT -> Surface.KEY_RIGHT;
            case InputConstants.KEY_LEFT -> Surface.KEY_LEFT;
            case InputConstants.KEY_DOWN -> Surface.KEY_DOWN;
            case InputConstants.KEY_UP -> Surface.KEY_UP;
            case InputConstants.KEY_PAGEUP -> Surface.KEY_PAGE_UP;
            case InputConstants.KEY_PAGEDOWN -> Surface.KEY_PAGE_DOWN;
            case InputConstants.KEY_HOME -> Surface.KEY_HOME;
            case InputConstants.KEY_END -> Surface.KEY_END;
            default -> -1;
        };
    }

    public static boolean ctrl(KeyEvent event) {
        return (event.modifiers() & CTRL_OR_GUI) != 0;
    }

    public static boolean printable(KeyEvent event) {
        int code = event.keycode();
        return code >= ' ' && code != 0x7F && (code & SCANCODE_MASK) == 0;
    }

    public static boolean mouseDown(int button) {
        if (button < 1 || button > 32) {
            return false;
        }
        return (SDLMouse.SDL_GetMouseState(null, null) & (1 << (button - 1))) != 0;
    }
}
