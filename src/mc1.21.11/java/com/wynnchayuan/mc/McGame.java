package com.wynnchayuan.mc;

import com.mojang.blaze3d.font.GlyphBitmap;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.wynnchayuan.client.ui.Surface;
import com.wynnchayuan.font.GlyphPixels;
import com.wynnchayuan.game.Game;
import com.wynnchayuan.game.GameTexture;
import com.wynnchayuan.game.TooltipEvent;
import com.wynntils.core.WynntilsMod;
import com.wynntils.core.components.Models;
import com.wynntils.models.territories.profile.TerritoryProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import org.lwjgl.system.MemoryUtil;

import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Consumer;

public final class McGame implements Game {

    private static final int CTRL_OR_SUPER = 2 | 8;

    @Override
    public String line() {
        return "1.21.11";
    }

    @Override
    public <T> Optional<T> visit(FormattedText text, FormattedText.StyledContentConsumer<T> consumer, Style style) {
        return text.visit(consumer, style);
    }

    @Override
    public <T> Optional<T> visit(FormattedText text, FormattedText.ContentConsumer<T> consumer) {
        return text.visit(consumer);
    }

    @Override
    public Screen screen() {
        return Minecraft.getInstance().screen;
    }

    @Override
    public void setScreen(Screen screen) {
        Minecraft.getInstance().setScreen(screen);
    }

    @Override
    public boolean overlayShowing() {
        return Minecraft.getInstance().getOverlay() != null;
    }

    @Override
    public ToastManager toasts() {
        return Minecraft.getInstance().getToastManager();
    }

    @Override
    public void systemMessage(Component message) {
        Minecraft.getInstance().player.displayClientMessage(message, false);
    }

    @Override
    public void title(Component title) {
        Minecraft.getInstance().gui.setTitle(title);
    }

    @Override
    public void subtitle(Component subtitle) {
        Minecraft.getInstance().gui.setSubtitle(subtitle);
    }

    @Override
    public double mouseX() {
        Minecraft mc = Minecraft.getInstance();
        return mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth()
                / Math.max(1, mc.getWindow().getScreenWidth());
    }

    @Override
    public double mouseY() {
        Minecraft mc = Minecraft.getInstance();
        return mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight()
                / Math.max(1, mc.getWindow().getScreenHeight());
    }

    @Override
    public void screenshot(Consumer<NativeImage> taken) {
        Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget(), taken);
    }

    @Override
    public void openPath(Path path) {
        Util.getPlatform().openPath(path);
    }

    @Override
    public void clickSound() {
        Minecraft.getInstance().getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    @Override
    public void confirmLink(Screen parent, String url) {
        ConfirmLinkScreen.confirmLinkNow(parent, url);
    }

    @Override
    public int surfaceKey(KeyEvent event) {
        return event.key();
    }

    @Override
    public boolean ctrlDown(KeyEvent event) {
        return (event.modifiers() & CTRL_OR_SUPER) != 0;
    }

    @Override
    public int surfaceButton(MouseButtonEvent event) {
        return switch (event.button()) {
            case InputConstants.MOUSE_BUTTON_LEFT -> Surface.MOUSE_LEFT;
            case InputConstants.MOUSE_BUTTON_RIGHT -> Surface.MOUSE_RIGHT;
            case InputConstants.MOUSE_BUTTON_MIDDLE -> Surface.MOUSE_MIDDLE;
            default -> -1;
        };
    }

    @Override
    public boolean printable(KeyEvent event) {
        return event.key() >= 0 && event.key() < GLFW.GLFW_KEY_ESCAPE;
    }

    @Override
    public boolean shiftDown() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getWindow() == null) {
            return false;
        }
        return InputConstants.isKeyDown(mc.getWindow(), GLFW.GLFW_KEY_LEFT_SHIFT)
                || InputConstants.isKeyDown(mc.getWindow(), GLFW.GLFW_KEY_RIGHT_SHIFT);
    }

    @Override
    public boolean held(InputConstants.Key key) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getWindow() == null || key == null || key.getValue() < 0) {
            return false;
        }
        return switch (key.getType()) {
            case KEYSYM -> InputConstants.isKeyDown(client.getWindow(), key.getValue());
            case MOUSE -> GLFW.glfwGetMouseButton(client.getWindow().handle(), key.getValue()) == GLFW.GLFW_PRESS;
            default -> false;
        };
    }

    @Override
    public InputConstants.Type keyboard() {
        return InputConstants.Type.KEYSYM;
    }

    @Override
    public GameTexture registerTexture(Identifier id, String label, NativeImage image) {
        DynamicTexture texture = new DynamicTexture(() -> label, image);
        Minecraft.getInstance().getTextureManager().register(id, texture);
        return new McTexture(texture);
    }

    @Override
    public void releaseTexture(Identifier id) {
        Minecraft.getInstance().getTextureManager().release(id);
    }

    @Override
    public String territoryAt(Vec3 position) {
        TerritoryProfile here = Models.Territory.getTerritoryProfileForPosition(position);
        return here == null ? null : here.getName();
    }

    @Override
    public void onItemTooltip(Consumer<TooltipEvent> handler) {
        WynntilsMod.registerEventListener(new McItemTooltips(handler));
    }

    private record McTexture(DynamicTexture texture) implements GameTexture {

        @Override
        public NativeImage pixels() {
            return texture.getPixels();
        }

        @Override
        public void upload() {
            texture.upload();
        }
    }

    @Override
    public GlyphBitmap glyphBitmap(GlyphPixels glyph) {
        return new PixelGlyph(glyph);
    }

    private record PixelGlyph(GlyphPixels glyph) implements GlyphBitmap {

        @Override
        public int getPixelWidth() {
            return glyph.width();
        }

        @Override
        public int getPixelHeight() {
            return glyph.height();
        }

        @Override
        public void upload(int x, int y, GpuTexture texture) {
            byte[] pixels = glyph.pixels();
            try (NativeImage image = new NativeImage(NativeImage.Format.LUMINANCE, glyph.width(), glyph.height(), false)) {
                MemoryUtil.memByteBuffer(image.getPointer(), pixels.length).put(pixels);
                RenderSystem.getDevice().createCommandEncoder()
                        .writeToTexture(texture, image, 0, 0, x, y, glyph.width(), glyph.height(), 0, 0);
            }
        }

        @Override
        public boolean isColored() {
            return false;
        }

        @Override
        public float getOversample() {
            return glyph.oversample();
        }

        @Override
        public float getBearingLeft() {
            return glyph.left();
        }

        @Override
        public float getBearingTop() {
            return glyph.top();
        }
    }
}
