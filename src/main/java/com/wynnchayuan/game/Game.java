package com.wynnchayuan.game;

import com.mojang.blaze3d.font.GlyphBitmap;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import com.wynnchayuan.font.GlyphPixels;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.function.Consumer;

public interface Game {

    static Game get() {
        return Holder.CURRENT;
    }

    String line();

    <T> Optional<T> visit(FormattedText text, FormattedText.StyledContentConsumer<T> consumer, Style style);

    <T> Optional<T> visit(FormattedText text, FormattedText.ContentConsumer<T> consumer);

    Screen screen();

    void setScreen(Screen screen);

    boolean overlayShowing();

    ToastManager toasts();

    void systemMessage(Component message);

    void title(Component title);

    void subtitle(Component subtitle);

    double mouseX();

    double mouseY();

    void screenshot(Consumer<NativeImage> taken);

    void openPath(Path path);

    void clickSound();

    void confirmLink(Screen parent, String url);

    int surfaceKey(KeyEvent event);

    boolean ctrlDown(KeyEvent event);

    int surfaceButton(MouseButtonEvent event);

    boolean printable(KeyEvent event);

    boolean shiftDown();

    boolean held(InputConstants.Key key);

    InputConstants.Type keyboard();

    GameTexture registerTexture(Identifier id, String label, NativeImage image);

    void releaseTexture(Identifier id);

    String territoryAt(Vec3 position);

    void onItemTooltip(Consumer<TooltipEvent> handler);

    GlyphBitmap glyphBitmap(GlyphPixels glyph);

    final class Holder {

        private static final Game CURRENT = ServiceLoader.load(Game.class, Game.class.getClassLoader())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("WynnChaYuan: no Minecraft version layer on the classpath"));

        private Holder() {}
    }
}
