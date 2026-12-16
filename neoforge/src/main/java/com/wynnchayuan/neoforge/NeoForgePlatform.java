package com.wynnchayuan.neoforge;

import com.mojang.blaze3d.platform.InputConstants;
import com.wynnchayuan.ModLog;
import com.wynnchayuan.WynnChaYuan;
import com.wynnchayuan.game.Gfx;
import com.wynnchayuan.mc.McGfx;
import com.wynnchayuan.platform.ClientCommands;
import com.wynnchayuan.platform.Loader;
import com.wynnchayuan.platform.Platform;
import com.wynnchayuan.platform.ScreenHooks;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientChatEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.lifecycle.ClientStartedEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforgespi.language.IModFileInfo;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

public final class NeoForgePlatform implements Platform {

    private static final List<KeyMapping.Category> CATEGORIES = new CopyOnWriteArrayList<>();
    private static final List<KeyMapping> KEYS = new CopyOnWriteArrayList<>();
    private static final List<BiConsumer<Gfx, DeltaTracker>> HUD = new CopyOnWriteArrayList<>();
    private static final List<BooleanSupplier> CHAT_HIDDEN = new CopyOnWriteArrayList<>();
    private static volatile boolean keysRegistered;

    static void wire(IEventBus modBus) {
        modBus.addListener(RegisterKeyMappingsEvent.class, event -> {
            CATEGORIES.forEach(event::registerCategory);
            KEYS.forEach(event::register);
            keysRegistered = true;
        });
        modBus.addListener(RegisterGuiLayersEvent.class, event -> {
            event.registerAboveAll(Identifier.fromNamespaceAndPath(WynnChaYuan.MOD_ID, "hud"),
                    (graphics, delta) -> {
                        Gfx gfx = new McGfx(graphics);
                        HUD.forEach(layer -> layer.accept(gfx, delta));
                    });
            event.wrapLayer(VanillaGuiLayers.CHAT, chat -> (graphics, delta) -> {
                if (CHAT_HIDDEN.stream().noneMatch(BooleanSupplier::getAsBoolean)) {
                    chat.render(graphics, delta);
                }
            });
        });
        NeoForgeScreens.wire(NeoForge.EVENT_BUS);
    }

    private static Optional<? extends ModContainer> container(String modId) {
        ModList mods = ModList.get();
        return mods == null ? Optional.empty() : mods.getModContainerById(modId);
    }

    @Override
    public Loader loader() {
        return Loader.NEOFORGE;
    }

    @Override
    public Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public Optional<String> modVersion(String modId) {
        return container(modId).map(c -> c.getModInfo().getVersion().toString());
    }

    @Override
    public boolean isModLoaded(String modId) {
        ModList mods = ModList.get();
        return mods != null && mods.isLoaded(modId);
    }

    @Override
    public Optional<Path> modJar(String modId) {
        ModList mods = ModList.get();
        IModFileInfo file = mods == null ? null : mods.getModFileById(modId);
        return Optional.ofNullable(file).map(f -> f.getFile().getFilePath());
    }

    @Override
    public String modOrigin(String modId) {
        ModList mods = ModList.get();
        IModFileInfo file = mods == null ? null : mods.getModFileById(modId);
        if (file == null) {
            return "（找不到模組）";
        }
        return file.getFile().getType() + " " + file.getFile().getFilePath();
    }

    @Override
    public KeyMapping.Category keyCategory(Identifier id) {
        KeyMapping.Category category = new KeyMapping.Category(id);
        CATEGORIES.add(category);
        return category;
    }

    @Override
    public KeyMapping registerKey(KeyMapping mapping) {
        if (keysRegistered) {
            ModLog.warn("按鍵 " + mapping.getName() + " 註冊得太晚，NeoForge 已經收完按鍵了");
        }
        KEYS.add(mapping);
        return mapping;
    }

    @Override
    public InputConstants.Key boundKey(KeyMapping mapping) {
        return mapping.getKey();
    }

    @Override
    public void onClientStarted(Consumer<Minecraft> action) {
        NeoForge.EVENT_BUS.addListener(ClientStartedEvent.class, event -> action.accept(event.getClient()));
    }

    @Override
    public void onClientTick(Consumer<Minecraft> action) {
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> action.accept(Minecraft.getInstance()));
    }

    @Override
    public void onDisconnect(Consumer<Minecraft> action) {
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class,
                event -> action.accept(Minecraft.getInstance()));
    }

    @Override
    public void onEntityClicked(Consumer<Entity> action) {
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.EntityInteract.class, event -> {
            if (event.getLevel().isClientSide()) {
                action.accept(event.getTarget());
            }
        });
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.EntityInteractSpecific.class, event -> {
            if (event.getLevel().isClientSide()) {
                action.accept(event.getTarget());
            }
        });
    }

    @Override
    public void onBlockClicked(Runnable action) {
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.RightClickBlock.class, event -> {
            if (event.getLevel().isClientSide()) {
                action.run();
            }
        });
    }

    @Override
    public void rewriteOutgoingChat(UnaryOperator<String> rewrite) {
        NeoForge.EVENT_BUS.addListener(ClientChatEvent.class, event -> event.setMessage(rewrite.apply(event.getMessage())));
    }

    @Override
    public void registerCommands(ClientCommands commands) {
        NeoForge.EVENT_BUS.addListener(RegisterClientCommandsEvent.class, event -> commands.register(event.getDispatcher()));
    }

    @Override
    public void afterScreenInit(Consumer<Screen> action) {
        NeoForgeScreens.afterInit(action);
    }

    @Override
    public ScreenHooks screen(Screen screen) {
        return NeoForgeScreens.of(screen);
    }

    @Override
    public void addHud(Identifier id, BiConsumer<Gfx, DeltaTracker> layer) {
        HUD.add(layer);
    }

    @Override
    public void hideChatWhen(BooleanSupplier hidden) {
        CHAT_HIDDEN.add(hidden);
    }
}
