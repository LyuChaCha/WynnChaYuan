package com.wynnchayuan.mc;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.wynnchayuan.game.GameTexture;
import com.wynnchayuan.translate.ErrorDebug;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

final class McTexture implements GameTexture {

    private static final Map<Identifier, McTexture> LIVE = new ConcurrentHashMap<>();

    private final NativeImage pixels;
    private final TextureResources gpu;

    private McTexture(NativeImage pixels, TextureResources gpu) {
        this.pixels = pixels;
        this.gpu = gpu;
    }

    static McTexture register(Identifier id, String label, NativeImage image) {
        TextureResources gpu = TextureResources.from2dImage(() -> label, image);
        McTexture texture = new McTexture(image, gpu);
        release(id);
        Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(gpu));
        LIVE.put(id, texture);
        return texture;
    }

    static void release(Identifier id) {
        if (id == null) {
            return;
        }
        McTexture texture = LIVE.remove(id);
        Minecraft.getInstance().getTextureManager().release(id);
        if (texture != null) {
            texture.close();
        }
    }

    @Override
    public NativeImage pixels() {
        return pixels;
    }

    @Override
    public void upload() {
        pixels.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), gpu.texture());
    }

    private void close() {
        try {
            gpu.close();
        } catch (Throwable t) {
            ErrorDebug.note("McTexture#close", null, t);
        }
        pixels.close();
    }
}
