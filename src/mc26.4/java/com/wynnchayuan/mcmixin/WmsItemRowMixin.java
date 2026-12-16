package com.wynnchayuan.mcmixin;

import com.wynnchayuan.mc.McGfx;
import com.wynnchayuan.render.WmsRows;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "me.a0g.gui.widgets.ItemButtonWidget", remap = false)
public abstract class WmsItemRowMixin {

    @Inject(method = "draw", at = @At("TAIL"), remap = false, require = 0)
    private void wynnchayuan$translatedName(GuiGraphicsExtractor graphics, int mouseX, int mouseY,
                                            float delta, CallbackInfo ci) {
        WmsRows.draw(new McGfx(graphics), this);
    }
}
