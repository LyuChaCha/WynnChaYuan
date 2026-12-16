package com.wynnchayuan.game;

import com.wynnchayuan.mc.McGfx;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public abstract class GameScreen extends Screen {

    protected GameScreen(Component title) {
        super(title);
    }

    @Override
    public final void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        draw(new McGfx(graphics), mouseX, mouseY, delta);
    }

    @Override
    public final void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        drawBackground(new McGfx(graphics), mouseX, mouseY, delta);
    }

    protected void draw(Gfx g, int mouseX, int mouseY, float delta) {
        super.render(McGfx.unwrap(g), mouseX, mouseY, delta);
    }

    protected void drawBackground(Gfx g, int mouseX, int mouseY, float delta) {
        super.renderBackground(McGfx.unwrap(g), mouseX, mouseY, delta);
    }
}
