package com.wynnchayuan.mixin;

import com.wynnchayuan.font.FontSwap;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.network.chat.FontDescription;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Font.class)
public abstract class FontGlyphsMixin {

    @Inject(method = "getGlyphSource", at = @At("RETURN"), cancellable = true, require = 0)
    private void wynnchayuan$swap(FontDescription description, CallbackInfoReturnable<GlyphSource> cir) {
        GlyphSource base = cir.getReturnValue();
        GlyphSource swapped = FontSwap.wrap(description, base);
        if (swapped != base) {
            cir.setReturnValue(swapped);
        }
    }
}
