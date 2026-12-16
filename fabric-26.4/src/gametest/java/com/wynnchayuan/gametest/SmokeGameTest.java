package com.wynnchayuan.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import com.wynnchayuan.client.ChatLogScreen;
import com.wynnchayuan.client.PositionScreen;
import com.wynnchayuan.client.SettingsScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

public final class SmokeGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        context.waitTicks(40);
        context.takeScreenshot("wcy-01-title");

        context.setScreen(SettingsScreen::new);
        context.waitTicks(20);
        context.takeScreenshot("wcy-02-settings");
        context.getInput().pressKey(InputConstants.KEY_DOWN);
        context.getInput().pressKey(InputConstants.KEY_PAGEDOWN);
        context.waitTicks(10);
        context.takeScreenshot("wcy-03-settings-keys");
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitTicks(10);

        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            world.getServer().runCommand("give @a minecraft:diamond_sword[custom_name='\"Sword of Testing\"']");
            world.getServer().runCommand("bossbar add wcy:test \"Boss Test\"");
            world.getServer().runCommand("bossbar set wcy:test players @a");
            context.waitTicks(20);
            context.getInput().pressKey(InputConstants.KEY_1);
            context.waitTicks(10);
            context.takeScreenshot("wcy-04-world");

            context.getInput().pressKey(options -> options.keyInventory);
            context.waitForScreen(InventoryScreen.class);
            context.waitTicks(10);
            context.takeScreenshot("wcy-05-inventory");
            context.setScreen(() -> null);
            context.waitTicks(5);

            context.setScreen(() -> new PositionScreen(null));
            context.waitTicks(10);
            context.takeScreenshot("wcy-06-position");
            context.setScreen(() -> new ChatLogScreen(null));
            context.waitTicks(10);
            context.takeScreenshot("wcy-07-chatlog");
            context.setScreen(() -> null);
            context.waitTicks(5);
        }
    }
}
