package com.wynnchayuan.mc;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.font.GlyphBitmap;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.blaze3d.platform.NativeImage;
import com.wynnchayuan.client.ui.Surface;
import com.wynnchayuan.game.Game;
import com.wynnchayuan.game.GameTexture;
import com.wynnchayuan.game.TooltipEvent;
import com.wynnchayuan.translate.ErrorDebug;
import com.wynntils.core.WynntilsMod;
import com.wynntils.core.components.Models;
import com.wynntils.models.territories.TerritoryInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.sdl.SDLMouse;

import java.net.URI;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Consumer;

public final class McGame implements Game {

    private static final int SCANCODE_MASK = 1 << 30;
    private static final int CTRL_OR_GUI = 0x00C0 | 0x0C00;

    @Override
    public String line() {
        return "26.4";
    }

    @Override
    public <T> Optional<T> visit(FormattedText text, FormattedText.StyledContentConsumer<T> consumer, Style style) {
        return text.visitUnbounded(consumer, style);
    }

    @Override
    public <T> Optional<T> visit(FormattedText text, FormattedText.ContentConsumer<T> consumer) {
        return text.visitUnbounded(consumer);
    }

    @Override
    public Screen screen() {
        return Minecraft.getInstance().gui.screen();
    }

    @Override
    public void setScreen(Screen screen) {
        Minecraft.getInstance().gui.setScreen(screen);
    }

    @Override
    public boolean overlayShowing() {
        return Minecraft.getInstance().gui.overlay() != null;
    }

    @Override
    public ToastManager toasts() {
        return Minecraft.getInstance().gui.toastManager();
    }

    @Override
    public void systemMessage(Component message) {
        Minecraft.getInstance().gui.chatListener().handleSystemMessage(message, false);
    }

    @Override
    public void title(Component title) {
        Minecraft.getInstance().gui.hud.setTitle(title);
    }

    @Override
    public void subtitle(Component subtitle) {
        Minecraft.getInstance().gui.hud.setSubtitle(subtitle);
    }

    @Override
    public double mouseX() {
        Minecraft mc = Minecraft.getInstance();
        return mc.mouseHandler.getScaledXPos(mc.getWindow());
    }

    @Override
    public double mouseY() {
        Minecraft mc = Minecraft.getInstance();
        return mc.mouseHandler.getScaledYPos(mc.getWindow());
    }

    @Override
    public void screenshot(Consumer<NativeImage> taken) {
        Screenshot.takeScreenshot(Minecraft.getInstance().gameRenderer.mainRenderTarget(), taken);
    }

    @Override
    public void openPath(Path path) {
        Blaze3D.openPath(path);
    }

    @Override
    public void clickSound() {
        Minecraft.getInstance().getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f, 0.25F));
    }

    @Override
    public void confirmLink(Screen parent, String url) {
        try {
            ConfirmLinkScreen.confirmLinkNow(parent, URI.create(url));
        } catch (IllegalArgumentException e) {
            ErrorDebug.note("McGame#confirmLink", url, e);
        }
    }

    @Override
    public int surfaceKey(KeyEvent event) {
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

    @Override
    public boolean ctrlDown(KeyEvent event) {
        return (event.modifiers() & CTRL_OR_GUI) != 0;
    }

    @Override
    public int surfaceButton(MouseButtonEvent event) {
        if (event.isLeftMouse()) {
            return Surface.MOUSE_LEFT;
        }
        if (event.isRightMouse()) {
            return Surface.MOUSE_RIGHT;
        }
        return event.isMiddleMouse() ? Surface.MOUSE_MIDDLE : -1;
    }

    @Override
    public boolean printable(KeyEvent event) {
        int code = event.keycode();
        return code >= ' ' && code != 0x7F && (code & SCANCODE_MASK) == 0;
    }

    @Override
    public boolean shiftDown() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getWindow() == null) {
            return false;
        }
        return InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)
                || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
    }

    @Override
    public boolean held(InputConstants.Key key) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getWindow() == null || key == null || key.getValue() <= 0) {
            return false;
        }
        return switch (key.getType()) {
            case KEYBOARD -> InputConstants.isKeyDown(key.getValue());
            case MOUSE -> mouseDown(key.getValue());
            default -> false;
        };
    }

    private static boolean mouseDown(int button) {
        if (button < 1 || button > 32) {
            return false;
        }
        return (SDLMouse.SDL_GetMouseState(null, null) & (1 << (button - 1))) != 0;
    }

    @Override
    public InputConstants.Type keyboard() {
        return InputConstants.Type.KEYBOARD;
    }

    @Override
    public GameTexture registerTexture(Identifier id, String label, NativeImage image) {
        return McTexture.register(id, label, image);
    }

    @Override
    public void releaseTexture(Identifier id) {
        McTexture.release(id);
    }

    @Override
    public String territoryAt(Vec3 position) {
        TerritoryInfo here = Models.Territory.getApiTerritoryInfoForPosition(position);
        return here == null ? null : here.getName();
    }

    @Override
    public void onItemTooltip(Consumer<TooltipEvent> handler) {
        WynntilsMod.registerEventListener(new McItemTooltips(handler));
    }

    @Override
    public GlyphBitmap lowered(GlyphBitmap bitmap, float dy) {
        return dy == 0 ? bitmap : new LoweredGlyph(bitmap, dy);
    }

    private record LoweredGlyph(GlyphBitmap glyph, float dy) implements GlyphBitmap {

        @Override
        public int getPixelWidth() {
            return glyph.getPixelWidth();
        }

        @Override
        public int getPixelHeight() {
            return glyph.getPixelHeight();
        }

        @Override
        public void upload(int x, int y, GpuTexture texture) {
            glyph.upload(x, y, texture);
        }

        @Override
        public boolean isColored() {
            return glyph.isColored();
        }

        @Override
        public float getOversample() {
            return glyph.getOversample();
        }

        @Override
        public float getLeft() {
            return glyph.getLeft();
        }

        @Override
        public float getRight() {
            return glyph.getRight();
        }

        @Override
        public float getTop() {
            return glyph.getTop() + dy;
        }

        @Override
        public float getBottom() {
            return glyph.getBottom() + dy;
        }

        @Override
        public float getBearingLeft() {
            return glyph.getBearingLeft();
        }

        @Override
        public float getBearingTop() {
            return glyph.getBearingTop() - dy;
        }
    }
}
