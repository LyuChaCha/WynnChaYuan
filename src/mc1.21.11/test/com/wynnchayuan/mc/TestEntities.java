package com.wynnchayuan.mc;

import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;

public final class TestEntities {

    private TestEntities() {}

    public static Display.TextDisplay textDisplay() {
        return new Display.TextDisplay(EntityType.TEXT_DISPLAY, null);
    }
}
