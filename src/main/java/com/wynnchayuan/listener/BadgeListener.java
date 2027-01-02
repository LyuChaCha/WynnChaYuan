package com.wynnchayuan.listener;

import com.wynnchayuan.WynnChaYuan;
import com.wynnchayuan.render.Badges;
import com.wynnchayuan.translate.ErrorDebug;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;

public final class BadgeListener {

    private BadgeListener() {}

    private static int entityIdOf(EntityRenderState state) {
        return state instanceof AvatarRenderState avatar
                ? avatar.id : -1;
    }

    public static void decorate(EntityRenderState state) {
        try {
            Component decorated = Badges.decorate(state.nameTag, entityIdOf(state));
            if (decorated != null) {
                state.nameTag = decorated;
            }
        } catch (Throwable t) {
            WynnChaYuan.store().noteEvent("render.badgeError");
            ErrorDebug.note("nametag.badge", null, t);
        }
    }
}
