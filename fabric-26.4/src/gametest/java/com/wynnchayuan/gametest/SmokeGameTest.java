package com.wynnchayuan.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import com.wynnchayuan.client.ChatLogScreen;
import com.wynnchayuan.client.PositionScreen;
import com.wynnchayuan.client.SettingsScreen;
import com.wynnchayuan.WynnChaYuan;
import com.wynnchayuan.font.FontCatalog;
import com.wynnchayuan.font.FontSwap;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class SmokeGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        context.waitTicks(40);
        context.takeScreenshot("wcy-01-title");
        try {
            fonts(context);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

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
            world.getServer().runCommand("give @a minecraft:diamond_sword[custom_name='\"Sword of Testing 測試之劍\"']");
            world.getServer().runCommand("bossbar add wcy:test \"Boss Test 首領測試：國王的試煉\"");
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

    private static void fonts(ClientGameTestContext context) throws IOException {
        Path folder = context.computeOnClient(client -> {
            Path dir = FontCatalog.folder(WynnChaYuan.configDir());
            Files.createDirectories(dir);
            byte[] broken = new byte[256];
            broken[1] = 1;
            Files.write(dir.resolve("broken.ttf"), broken);
            String extra = System.getProperty("wcy.gametest.font");
            if (extra != null && Files.isRegularFile(Path.of(extra))) {
                Files.copy(Path.of(extra), dir.resolve(Path.of(extra).getFileName()),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            return dir;
        });

        pick(context, "file:broken.ttf");
        expect(context, FontSwap.State.FAILED, "壞掉的字型檔安靜退回原本的字");

        String extra = System.getProperty("wcy.gametest.font");
        if (extra != null && Files.isRegularFile(folder.resolve(Path.of(extra).getFileName()))) {
            pick(context, FontCatalog.FILE + Path.of(extra).getFileName());
            expect(context, FontSwap.State.READY, "玩家放的字型讀得進來");
            context.setScreen(SettingsScreen::new);
            context.waitTicks(20);
            context.takeScreenshot("wcy-01b-user-font");
            context.setScreen(() -> null);
        }

        pick(context, FontCatalog.SOURCE_HAN);
        expect(context, FontSwap.State.READY, "內附思源黑體讀得進來");
        int glyphs = context.computeOnClient(client -> FontSwap.status().glyphs());
        if (glyphs < 3000) {
            throw new AssertionError("思源黑體只換到 " + glyphs + " 個字");
        }
    }

    private static void pick(ClientGameTestContext context, String id) {
        context.runOnClient(client -> WynnChaYuan.config().setTextFont(id));
        context.waitTicks(3);
    }

    private static void expect(ClientGameTestContext context, FontSwap.State state, String what) {
        FontSwap.Status status = context.computeOnClient(client -> FontSwap.status());
        System.out.println("[WCY gametest] " + what + "：" + status);
        if (status.state() != state) {
            throw new AssertionError(what + "，結果是 " + status);
        }
    }
}
