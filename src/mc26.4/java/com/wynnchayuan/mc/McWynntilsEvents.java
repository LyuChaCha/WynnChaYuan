package com.wynnchayuan.mc;

import com.wynnchayuan.listener.BadgeListener;
import com.wynnchayuan.listener.RenderListener;
import com.wynntils.mc.event.PlayerNameDisplaySubmitEvent;
import com.wynntils.mc.event.TooltipExtractEvent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

public final class McWynntilsEvents {

    // WynnMod 最先跑且會重建整行，故用 HIGHEST 改 state.nameTag
    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public void onPlayerNametag(PlayerNameDisplaySubmitEvent event) {
        BadgeListener.decorate(event.getEntityRenderState());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onTooltipPosition(TooltipExtractEvent.Position event) {
        ClientTooltipPositioner moved = RenderListener.movedTooltip(event.getPositioner());
        if (moved != null) {
            event.setPositioner(moved);
        }
    }
}
