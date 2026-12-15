package com.wynnchayuan.client;

import com.wynnchayuan.translate.ErrorDebug;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;

import java.net.URI;

public final class Links {

    private Links() {}

    public static void confirm(Screen parent, String url) {
        try {
            ConfirmLinkScreen.confirmLinkNow(parent, URI.create(url));
        } catch (IllegalArgumentException e) {
            ErrorDebug.note("Links#confirm", url, e);
        }
    }
}
