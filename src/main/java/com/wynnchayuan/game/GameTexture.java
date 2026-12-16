package com.wynnchayuan.game;

import com.mojang.blaze3d.platform.NativeImage;

public interface GameTexture {

    NativeImage pixels();

    void upload();
}
