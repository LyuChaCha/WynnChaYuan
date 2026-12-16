package com.wynnchayuan.mc;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.Level;
import sun.misc.Unsafe;

import java.lang.reflect.Field;

public final class TestEntities {

    private static int nextEntityId;

    private TestEntities() {}

    public static Display.TextDisplay textDisplay() {
        try {
            Field theUnsafe = Unsafe.class.getDeclaredField("theUnsafe");
            theUnsafe.setAccessible(true);
            Level level = (Level) ((Unsafe) theUnsafe.get(null)).allocateInstance(ClientLevel.class);
            Display.TextDisplay display = new Display.TextDisplay(EntityTypes.TEXT_DISPLAY, level);
            display.setId(++nextEntityId);
            return display;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
