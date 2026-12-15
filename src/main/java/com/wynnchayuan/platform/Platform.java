package com.wynnchayuan.platform;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;

import java.nio.file.Path;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

public interface Platform {

    static Platform get() {
        return Holder.CURRENT;
    }

    Loader loader();

    Path configDir();

    Optional<String> modVersion(String modId);

    boolean isModLoaded(String modId);

    Optional<Path> modJar(String modId);

    String modOrigin(String modId);

    KeyMapping.Category keyCategory(Identifier id);

    KeyMapping registerKey(KeyMapping mapping);

    InputConstants.Key boundKey(KeyMapping mapping);

    void onClientStarted(Consumer<Minecraft> action);

    void onClientTick(Consumer<Minecraft> action);

    void onDisconnect(Consumer<Minecraft> action);

    void onEntityClicked(Consumer<Entity> action);

    void onBlockClicked(Runnable action);

    void rewriteOutgoingChat(UnaryOperator<String> rewrite);

    void registerCommands(ClientCommands commands);

    void afterScreenInit(Consumer<Screen> action);

    ScreenHooks screen(Screen screen);

    void addHud(Identifier id, BiConsumer<GuiGraphicsExtractor, DeltaTracker> layer);

    void hideChatWhen(BooleanSupplier hidden);

    final class Holder {

        private static final Platform CURRENT = ServiceLoader.load(Platform.class, Platform.class.getClassLoader())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("WynnChaYuan: no loader platform on the classpath"));

        private Holder() {}
    }
}
