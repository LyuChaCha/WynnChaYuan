package com.wynnchayuan.fabric;

import com.wynnchayuan.WynnChaYuan;
import net.fabricmc.api.ClientModInitializer;

public final class WynnChaYuanFabric implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        WynnChaYuan.start();
    }
}
