package com.wynnchayuan.mc;

import com.wynnchayuan.game.Gfx;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.PlayerSkin;
import org.joml.Matrix3x2fStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

public record McGfx(GuiGraphics g) implements Gfx {

    public static GuiGraphics unwrap(Gfx gfx) {
        return ((McGfx) gfx).g;
    }

    @Override
    public int guiWidth() {
        return g.guiWidth();
    }

    @Override
    public int guiHeight() {
        return g.guiHeight();
    }

    @Override
    public Matrix3x2fStack pose() {
        return g.pose();
    }

    @Override
    public void nextStratum() {
        g.nextStratum();
    }

    @Override
    public void enableScissor(int x0, int y0, int x1, int y1) {
        g.enableScissor(x0, y0, x1, y1);
    }

    @Override
    public void disableScissor() {
        g.disableScissor();
    }

    @Override
    public void fill(int x0, int y0, int x1, int y1, int argb) {
        g.fill(x0, y0, x1, y1, argb);
    }

    @Override
    public void renderOutline(int x, int y, int width, int height, int argb) {
        g.renderOutline(x, y, width, height, argb);
    }

    @Override
    public void drawString(Font font, String text, int x, int y, int argb) {
        g.drawString(font, text, x, y, argb);
    }

    @Override
    public void drawString(Font font, String text, int x, int y, int argb, boolean shadow) {
        g.drawString(font, text, x, y, argb, shadow);
    }

    @Override
    public void drawString(Font font, Component text, int x, int y, int argb) {
        g.drawString(font, text, x, y, argb);
    }

    @Override
    public void drawString(Font font, Component text, int x, int y, int argb, boolean shadow) {
        g.drawString(font, text, x, y, argb, shadow);
    }

    @Override
    public void drawString(Font font, FormattedCharSequence text, int x, int y, int argb) {
        g.drawString(font, text, x, y, argb);
    }

    @Override
    public void drawString(Font font, FormattedCharSequence text, int x, int y, int argb, boolean shadow) {
        g.drawString(font, text, x, y, argb, shadow);
    }

    @Override
    public void drawCenteredString(Font font, Component text, int x, int y, int argb) {
        g.drawCenteredString(font, text, x, y, argb);
    }

    @Override
    public void blit(Identifier texture, int x, int y, float u, float v, int width, int height,
                     int textureWidth, int textureHeight) {
        g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, u, v, width, height, textureWidth, textureHeight);
    }

    @Override
    public void blit(Identifier texture, int x, int y, float u, float v, int width, int height,
                     int textureWidth, int textureHeight, int argb) {
        g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, u, v, width, height, textureWidth, textureHeight, argb);
    }

    @Override
    public void blit(Identifier texture, int x, int y, float u, float v, int width, int height,
                     int regionWidth, int regionHeight, int textureWidth, int textureHeight) {
        g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, u, v, width, height, regionWidth, regionHeight,
                textureWidth, textureHeight);
    }

    @Override
    public void blit(Identifier texture, int x, int y, float u, float v, int width, int height,
                     int regionWidth, int regionHeight, int textureWidth, int textureHeight, int argb) {
        g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, u, v, width, height, regionWidth, regionHeight,
                textureWidth, textureHeight, argb);
    }

    @Override
    public void blit(Identifier texture, int x0, int y0, int x1, int y1, float u0, float u1, float v0, float v1) {
        g.blit(texture, x0, y0, x1, y1, u0, u1, v0, v1);
    }

    @Override
    public void renderTooltip(Font font, List<ClientTooltipComponent> lines, int x, int y,
                              ClientTooltipPositioner positioner, Identifier background) {
        g.renderTooltip(font, lines, x, y, positioner, background);
    }

    @Override
    public void submitEntityRenderState(EntityRenderState state, float scale, Vector3f translation,
                                        Quaternionf rotation, Quaternionf cameraAngle,
                                        int x0, int y0, int x1, int y1) {
        g.submitEntityRenderState(state, scale, translation, rotation, cameraAngle, x0, y0, x1, y1);
    }

    @Override
    public void playerFace(PlayerSkin skin, int x, int y, int size) {
        PlayerFaceRenderer.draw(g, skin, x, y, size);
    }
}
