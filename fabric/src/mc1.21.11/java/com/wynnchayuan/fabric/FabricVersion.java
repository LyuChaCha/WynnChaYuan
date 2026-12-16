package com.wynnchayuan.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import com.wynnchayuan.game.Gfx;
import com.wynnchayuan.mc.McGfx;
import com.wynnchayuan.platform.ScreenHooks;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;

import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;

final class FabricVersion {

    private FabricVersion() {}

    static KeyMapping registerKey(KeyMapping mapping) {
        return KeyBindingHelper.registerKeyBinding(mapping);
    }

    static InputConstants.Key boundKey(KeyMapping mapping) {
        return KeyBindingHelper.getBoundKeyOf(mapping);
    }

    static void addHud(Identifier id, BiConsumer<Gfx, DeltaTracker> layer) {
        HudElementRegistry.addLast(id, (g, tick) -> layer.accept(new McGfx(g), tick));
    }

    static void hideChatWhen(BooleanSupplier hidden) {
        HudElementRegistry.replaceElement(VanillaHudElements.CHAT, chat -> (g, tick) -> {
            if (!hidden.getAsBoolean()) {
                chat.render(g, tick);
            }
        });
    }

    static void afterRender(Screen screen, ScreenHooks.Render render) {
        ScreenEvents.afterRender(screen).register(
                (s, g, mouseX, mouseY, partial) -> render.render(new McGfx(g), mouseX, mouseY, partial));
    }
}
