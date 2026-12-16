package com.wynnchayuan.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import com.wynnchayuan.game.Gfx;
import com.wynnchayuan.mc.McGfx;
import com.wynnchayuan.platform.ScreenHooks;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;

import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;

final class FabricVersion {

    private FabricVersion() {}

    static KeyMapping registerKey(KeyMapping mapping) {
        return KeyMappingHelper.registerKeyMapping(mapping);
    }

    static InputConstants.Key boundKey(KeyMapping mapping) {
        return KeyMappingHelper.getBoundKeyOf(mapping);
    }

    static void addHud(Identifier id, BiConsumer<Gfx, DeltaTracker> layer) {
        HudElementRegistry.addLast(id, g -> layer.accept(new McGfx(g), g.deltaTracker()));
    }

    static void hideChatWhen(BooleanSupplier hidden) {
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

    static void afterRender(Screen screen, ScreenHooks.Render render) {
        ScreenEvents.afterExtract(screen).register(
                (s, g) -> render.render(new McGfx(g), g.mouseX(), g.mouseY(), g.partialTicks()));
    }
}
