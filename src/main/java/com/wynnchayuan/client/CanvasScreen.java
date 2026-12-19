package com.wynnchayuan.client;

import com.wynnchayuan.WynnChaYuan;
import com.wynnchayuan.client.ui.Shell;
import com.wynnchayuan.client.ui.Surface;
import com.wynnchayuan.game.Game;
import com.wynnchayuan.game.GameScreen;
import com.wynnchayuan.game.Gfx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

abstract class CanvasScreen extends GameScreen {

    protected final Screen parent;

    protected CanvasScreen(Component title, Screen parent) {
        super(title);
        this.parent = parent;
    }

    protected abstract Surface view();

    @Override
    protected void draw(Gfx g, int mouseX, int mouseY, float delta) {
        Minecraft mc = Minecraft.getInstance();
        GuiCanvas canvas = new GuiCanvas(g, this.font, mc.getWindow().getGuiScale());
        canvas.begin();
        try {
            double mx = Game.get().mouseX();
            double my = Game.get().mouseY();
            view().render(canvas, this.width, this.height, mx, my, Util.getMillis());
        } finally {
            canvas.end();
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return view().mouseDown(event.x(), event.y(), Game.get().surfaceButton(event));
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return view().mouseDrag(event.x(), event.y());
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        return view().mouseUp();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        return view().scroll(dy);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (view().key(Game.get().surfaceKey(event), Game.get().ctrlDown(event))) {
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return view().typed(event.codepointAsString());
    }

    @Override
    public void onClose() {
        Game.get().setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    static final Shell SHELL = new Shell() {
        @Override
        public int accent() {
            return WynnChaYuan.config().themeARGB();
        }

        @Override
        public int frame() {
            return WynnChaYuan.config().accentARGB();
        }

        @Override
        public boolean blurred() {
            return Minecraft.getInstance().options.getMenuBackgroundBlurriness() > 0;
        }

        @Override
        public String tr(String key, Object... args) {
            return T.s(key, args);
        }

        @Override
        public String language() {
            String pinned = T.pinnedLanguage();
            return pinned != null ? pinned
                    : Minecraft.getInstance().getLanguageManager().getSelected();
        }

        @Override
        public void click() {
            Game.get().clickSound();
        }
    };
}
