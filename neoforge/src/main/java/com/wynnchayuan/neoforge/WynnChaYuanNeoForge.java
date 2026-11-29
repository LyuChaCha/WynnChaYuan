package com.wynnchayuan.neoforge;

import com.wynnchayuan.WynnChaYuan;
import com.wynnchayuan.client.SettingsScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

@Mod(value = WynnChaYuan.MOD_ID, dist = Dist.CLIENT)
public final class WynnChaYuanNeoForge {

    public WynnChaYuanNeoForge(IEventBus modBus, ModContainer container) {
        NeoForgePlatform.wire(modBus);
        container.registerExtensionPoint(IConfigScreenFactory.class,
                (IConfigScreenFactory) (mod, parent) -> new SettingsScreen(parent));
        WynnChaYuan.start();
    }
}
