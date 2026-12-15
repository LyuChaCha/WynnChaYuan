package com.wynnchayuan.listener;

import com.mojang.blaze3d.platform.InputConstants;
import com.wynnchayuan.ModConfig;
import com.wynnchayuan.WynnChaYuan;
import com.wynnchayuan.render.DialogueOverlay;
import com.wynnchayuan.render.LookAtTranslator;
import com.wynnchayuan.render.PanelPreview;
import com.wynnchayuan.render.PendingTooltip;
import com.wynnchayuan.render.TooltipPanel;
import com.wynnchayuan.render.TooltipScaleProbe;
import com.wynnchayuan.render.TrackerOverlay;
import com.wynnchayuan.render.WynnventoryLayout;
import com.wynnchayuan.translate.ErrorDebug;
import com.wynnchayuan.translate.LineTranslator;
import com.wynntils.core.text.StyledText;
import com.wynntils.mc.event.ItemTooltipRenderEvent;
import com.wynntils.mc.event.TooltipRenderEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

import java.util.List;
import java.util.function.Supplier;

public final class RenderListener {

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onTooltip(ItemTooltipRenderEvent event) {
        try {
            GuiTextCapture.record(event.getTooltips(), event.getItemStack());
        } catch (Throwable t) {
            ErrorDebug.note("RenderListener#onTooltip", null, t);
            WynnChaYuan.store().noteEvent("capture.guiError");
        }
        ModConfig.TooltipMode mode = WynnChaYuan.config().tooltipMode();
        if (mode == ModConfig.TooltipMode.OFF) {
            return;
        }
        if (mode == ModConfig.TooltipMode.REPLACE) {
            replaceInPlace(event);
            return;
        }
        boolean push = false;
        try {
            push = TooltipPanel.wouldPush(event.getTooltips(),
                    event.getGuiGraphics().mouseX(), event.getGuiGraphics().mouseY(), WynnChaYuan.translations());
        } catch (Throwable t) {
            ErrorDebug.note("RenderListener#onTooltip", null, t);
            push = false;
        }
        if (push) {
            event.setCanceled(true);
        }
        PendingTooltip.set(event.getTooltips(), event.getGuiGraphics().mouseX(), event.getGuiGraphics().mouseY(), push);
    }



    public static boolean shiftHeld() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getWindow() == null) {
            return false;
        }
        return InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)
                || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
    }

    private static ModConfig.ItemNames peeked(ModConfig config) {
        ModConfig.ItemNames mode = config.itemNames();
        if (!config.shiftPeekNames()
                || mode == ModConfig.ItemNames.BOTH
                || !shiftHeld()) {
            return mode;
        }
        return mode == ModConfig.ItemNames.ON
                ? ModConfig.ItemNames.OFF
                : ModConfig.ItemNames.ON;
    }

    private static void withPeek(Runnable body) {
        withPeek(() -> {
            body.run();
            return null;
        });
    }

    private static <T> T withPeek(Supplier<T> body) {
        ModConfig config = WynnChaYuan.config();
        WynnChaYuan.translations().setNameMode(peeked(config));
        WynnChaYuan.translations().setPeekPlainNames(
                config.itemNames() != ModConfig.ItemNames.OFF && config.shiftPeekNames() && shiftHeld());
        try {
            return body.get();
        } finally {
            WynnChaYuan.translations().setNameMode(config.itemNames());
            WynnChaYuan.translations().setPeekPlainNames(false);
        }
    }

    public static List<Component> translateForeign(List<Component> lines) {
        return withPeek(() -> TooltipPanel.translateInPlace(lines, WynnChaYuan.translations()));
    }

    private void replaceInPlace(ItemTooltipRenderEvent event) {
        try {
            List<Component> original = event.getTooltips();
            if (original == null || original.isEmpty()) {
                return;
            }
            List<Component> out = withPeek(() -> TooltipPanel
                    .translateInPlace(original, WynnChaYuan.translations()));
            if (!out.isEmpty()) {
                event.setTooltips(out);
                WynnChaYuan.store().noteEvent("tooltip.replaced");
                PendingTooltip.set(out, event.getGuiGraphics().mouseX(), event.getGuiGraphics().mouseY());
            }
        } catch (Throwable t) {
            WynnChaYuan.store().noteEvent("render.replaceError");
            ErrorDebug.note("tooltip.replace", firstLine(event), t);
        }
    }

    public static List<Component> inPlaceLines(List<Component> original) {
        try {
            List<Component> out = withPeek(() -> TooltipPanel
                    .translateInPlace(original, WynnChaYuan.translations()));
            return out == null || out.isEmpty() ? original : out;
        } catch (Throwable t) {
            ErrorDebug.note("RenderListener#inPlaceLines", null, t);
            return original;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onTooltipPosition(TooltipRenderEvent.Position event) {
        try {
            if (TooltipScaleProbe.fittingEnabled()) {
                return;
            }
            var moved = WynnventoryLayout.shift(event.getPositioner(), 1f);
            if (moved != null) {
                event.setPositioner(moved);
            }
        } catch (Throwable t) {
            ErrorDebug.note("RenderListener#onTooltipPosition", null, t);
        }
    }

    private static String firstLine(ItemTooltipRenderEvent event) {
        List<Component> lines = event.getTooltips();
        return lines == null || lines.isEmpty() ? null : lines.get(0).getString();
    }

    public static void renderAfterScreen(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        ModConfig.TooltipMode mode = WynnChaYuan.config().tooltipMode();
        if (mode == ModConfig.TooltipMode.REPLACE) {
            List<Component> replaced = PendingTooltip.take();
            if (!replaced.isEmpty()) {
                TooltipPanel.noteShot(graphics, replaced,
                        PendingTooltip.mouseX(), PendingTooltip.mouseY());
            }
            return;
        }
        if (mode != ModConfig.TooltipMode.PANEL) {
            PendingTooltip.take();
            return;
        }
        List<Component> tooltip = PendingTooltip.take();
        if (tooltip.isEmpty()) {
            return;
        }
        try {
            List<Component> shown = tooltip;
            withPeek(() -> TooltipPanel.render(graphics, shown,
                    PendingTooltip.mouseX(), PendingTooltip.mouseY(),
                    WynnChaYuan.translations()));
        } catch (Throwable t) {
            WynnChaYuan.store().noteEvent("render.tooltipError");
            ErrorDebug.note("tooltip.panel",
                    tooltip.isEmpty() ? null : tooltip.get(0).getString(), t);
        }
    }

    public static void renderHud(GuiGraphicsExtractor graphics) {
        ChatBlock.tick();
        if (PanelPreview.editing()) {
            return;
        }
        boolean inPlace = WynnChaYuan.config().dialogueMode()
                        == ModConfig.DialogueMode.REPLACE
                || WynnChaYuan.config().choiceMode()
                        == ModConfig.DialogueMode.PANEL;
        if (!WynnChaYuan.config().showOverlays() && !inPlace) {
            return;
        }
        try {
            DialogueOverlay.render(graphics);
            if (!WynnChaYuan.config().showOverlays()) {
                return;
            }
            TrackerOverlay.render(graphics);
            LookAtTranslator.render(graphics);
        } catch (Throwable t) {
            ErrorDebug.note("RenderListener#renderHud", null, t);
            WynnChaYuan.store().noteEvent("render.dialogueError");
        }
    }
}
