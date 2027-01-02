package com.wynnchayuan.mc;

import com.wynnchayuan.game.TooltipEvent;
import com.wynntils.mc.event.ItemTooltipExtractEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

import java.util.List;
import java.util.function.Consumer;

public record McItemTooltips(Consumer<TooltipEvent> handler) {

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onTooltip(ItemTooltipExtractEvent event) {
        handler.accept(new Rendering(event));
    }

    private record Rendering(ItemTooltipExtractEvent event) implements TooltipEvent {

        @Override
        public List<Component> tooltips() {
            return event.getTooltips();
        }

        @Override
        public void setTooltips(List<Component> tooltips) {
            event.setTooltips(tooltips);
        }

        @Override
        public ItemStack itemStack() {
            return event.getItemStack();
        }

        @Override
        public int mouseX() {
            return event.getGuiGraphics().mouseX();
        }

        @Override
        public int mouseY() {
            return event.getGuiGraphics().mouseY();
        }

        @Override
        public void cancel() {
            event.setCanceled(true);
        }
    }
}
