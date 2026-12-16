package com.wynnchayuan.game;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.PlayerSkin;
import org.joml.Matrix3x2fStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

public interface Gfx {

    int guiWidth();

    int guiHeight();

    Matrix3x2fStack pose();

    void nextStratum();

    void enableScissor(int x0, int y0, int x1, int y1);

    void disableScissor();

    void fill(int x0, int y0, int x1, int y1, int argb);

    void renderOutline(int x, int y, int width, int height, int argb);

    void drawString(Font font, String text, int x, int y, int argb);

    void drawString(Font font, String text, int x, int y, int argb, boolean shadow);

    void drawString(Font font, Component text, int x, int y, int argb);

    void drawString(Font font, Component text, int x, int y, int argb, boolean shadow);

    void drawString(Font font, FormattedCharSequence text, int x, int y, int argb);

    void drawString(Font font, FormattedCharSequence text, int x, int y, int argb, boolean shadow);

    void drawCenteredString(Font font, Component text, int x, int y, int argb);

    void blit(Identifier texture, int x, int y, float u, float v, int width, int height,
              int textureWidth, int textureHeight);

    void blit(Identifier texture, int x, int y, float u, float v, int width, int height,
              int textureWidth, int textureHeight, int argb);

    void blit(Identifier texture, int x, int y, float u, float v, int width, int height,
              int regionWidth, int regionHeight, int textureWidth, int textureHeight);

    void blit(Identifier texture, int x, int y, float u, float v, int width, int height,
              int regionWidth, int regionHeight, int textureWidth, int textureHeight, int argb);

    void blit(Identifier texture, int x0, int y0, int x1, int y1, float u0, float u1, float v0, float v1);

    void renderTooltip(Font font, List<ClientTooltipComponent> lines, int x, int y,
                       ClientTooltipPositioner positioner, Identifier background);

    void submitEntityRenderState(EntityRenderState state, float scale, Vector3f translation,
                                 Quaternionf rotation, Quaternionf cameraAngle,
                                 int x0, int y0, int x1, int y1);

    void playerFace(PlayerSkin skin, int x, int y, int size);
}
