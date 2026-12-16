package com.wynnchayuan.game;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;

public interface TooltipEvent {

    List<Component> tooltips();

    void setTooltips(List<Component> tooltips);

    ItemStack itemStack();

    int mouseX();

    int mouseY();

    void cancel();
}
