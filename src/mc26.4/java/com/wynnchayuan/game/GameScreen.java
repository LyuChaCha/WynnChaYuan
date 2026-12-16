package com.wynnchayuan.game;

import com.wynnchayuan.mc.McGfx;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public abstract class GameScreen extends Screen {

    protected GameScreen(Component title) {
        super(title);
    }

    @Override
    public final void extractRenderState(GuiGraphicsExtractor graphics) {
        draw(new McGfx(graphics), graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
    }

    @Override
    public final void extractBackground(GuiGraphicsExtractor graphics) {
        drawBackground(new McGfx(graphics), graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
    }

    protected void draw(Gfx g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(McGfx.unwrap(g));
    }

    protected void drawBackground(Gfx g, int mouseX, int mouseY, float delta) {
        super.extractBackground(McGfx.unwrap(g));
    }
}
