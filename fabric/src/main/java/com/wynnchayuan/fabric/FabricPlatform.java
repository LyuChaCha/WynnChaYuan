package com.wynnchayuan.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import com.wynnchayuan.platform.ClientCommands;
import com.wynnchayuan.platform.Loader;
import com.wynnchayuan.platform.Platform;
import com.wynnchayuan.platform.ScreenHooks;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;

import java.nio.file.Path;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

public final class FabricPlatform implements Platform {

    @Override
    public Loader loader() {
        return Loader.FABRIC;
    }

    @Override
    public Path configDir() {
        return FabricLoader.getInstance().getConfigDir();
    }

    @Override
    public Optional<String> modVersion(String modId) {
        return FabricLoader.getInstance().getModContainer(modId)
                .map(c -> c.getMetadata().getVersion().getFriendlyString());
    }

    @Override
    public boolean isModLoaded(String modId) {
        return FabricLoader.getInstance().isModLoaded(modId);
    }

    @Override
    public Optional<Path> modJar(String modId) {
        return FabricLoader.getInstance().getModContainer(modId)
                .map(mod -> mod.getOrigin().getPaths())
                .filter(paths -> paths.size() == 1)
                .map(paths -> paths.get(0));
    }

    @Override
    public String modOrigin(String modId) {
        return FabricLoader.getInstance().getModContainer(modId).map(mod -> {
                    var origin = mod.getOrigin();
                    String paths;
                    try {
                        paths = String.valueOf(origin.getPaths());
                    } catch (Throwable t) {
                        paths = "（沒有路徑：" + t.getClass().getSimpleName() + "）";
                    }
                    return origin.getKind() + " " + paths;
                })
                .orElse("（找不到模組）");
    }

    @Override
    public KeyMapping.Category keyCategory(Identifier id) {
        return KeyMapping.Category.register(id);
    }

    @Override
    public KeyMapping registerKey(KeyMapping mapping) {
        return KeyMappingHelper.registerKeyMapping(mapping);
    }

    @Override
    public InputConstants.Key boundKey(KeyMapping mapping) {
        return KeyMappingHelper.getBoundKeyOf(mapping);
    }

    @Override
    public void onClientStarted(Consumer<Minecraft> action) {
        ClientLifecycleEvents.CLIENT_STARTED.register(action::accept);
    }

    @Override
    public void onClientTick(Consumer<Minecraft> action) {
        ClientTickEvents.END_CLIENT_TICK.register(action::accept);
    }

    @Override
    public void onDisconnect(Consumer<Minecraft> action) {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> action.accept(client));
    }

    @Override
    public void onEntityClicked(Consumer<Entity> action) {
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClientSide()) {
                action.accept(entity);
            }
            return InteractionResult.PASS;
        });
    }

    @Override
    public void onBlockClicked(Runnable action) {
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (world.isClientSide()) {
                action.run();
            }
            return InteractionResult.PASS;
        });
    }

    @Override
    public void rewriteOutgoingChat(UnaryOperator<String> rewrite) {
        ClientSendMessageEvents.MODIFY_CHAT.register(rewrite::apply);
    }

    @Override
    public void registerCommands(ClientCommands commands) {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> commands.register(dispatcher));
    }

    @Override
    public void afterScreenInit(Consumer<Screen> action) {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> action.accept(screen));
    }

    @Override
    public ScreenHooks screen(Screen screen) {
        return new FabricScreenHooks(screen);
    }

    @Override
    public void addHud(Identifier id, BiConsumer<GuiGraphicsExtractor, DeltaTracker> layer) {
        HudElementRegistry.addLast(id, g -> layer.accept(g, g.deltaTracker()));
    }

    @Override
    public void hideChatWhen(BooleanSupplier hidden) {
        HudElementRegistry.replaceElement(VanillaHudElements.CHAT, chat -> new HudElement() {
            @Override
            public void update(DeltaTracker tick) {
                chat.update(tick);
            }

            @Override
            public void extractRenderState(GuiGraphicsExtractor g) {
                if (!hidden.getAsBoolean()) {
                    chat.extractRenderState(g);
                }
            }
        });
    }
}
