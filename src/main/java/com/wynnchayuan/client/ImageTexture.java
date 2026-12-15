package com.wynnchayuan.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.wynnchayuan.translate.ErrorDebug;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class ImageTexture {

    private static final Map<Identifier, ImageTexture> LIVE = new ConcurrentHashMap<>();

    private final NativeImage pixels;
    private final TextureResources gpu;

    private ImageTexture(NativeImage pixels, TextureResources gpu) {
        this.pixels = pixels;
        this.gpu = gpu;
    }

    public static ImageTexture register(Identifier id, String label, NativeImage image) {
        TextureResources gpu = TextureResources.from2dImage(() -> label, image);
        ImageTexture texture = new ImageTexture(image, gpu);
        release(id);
        Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(gpu));
        LIVE.put(id, texture);
        return texture;
    }

    public static void release(Identifier id) {
        if (id == null) {
            return;
        }
        ImageTexture texture = LIVE.remove(id);
        Minecraft.getInstance().getTextureManager().release(id);
        if (texture != null) {
            texture.close();
        }
    }

    public NativeImage pixels() {
        return pixels;
    }

    public void upload() {
        pixels.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), gpu.texture());
    }

    private void close() {
        try {
            gpu.close();
        } catch (Throwable t) {
            ErrorDebug.note("ImageTexture#close", null, t);
        }
        pixels.close();
    }
}
