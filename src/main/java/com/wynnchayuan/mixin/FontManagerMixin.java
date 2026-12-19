package com.wynnchayuan.mixin;

import com.wynnchayuan.font.FontSwap;
import net.minecraft.client.gui.font.FontManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FontManager.class)
public abstract class FontManagerMixin {

    @Inject(method = "apply", at = @At("TAIL"), require = 0)
    private void wynnchayuan$reloaded(CallbackInfo ci) {
        FontManagerAccess manager = (FontManagerAccess) (Object) this;
        FontSwap.attach(id -> ((FontSetAccess) manager.wynnchayuan$fontSet(id)).wynnchayuan$activeProviders());
    }

    @Inject(method = "updateOptions", at = @At("TAIL"), require = 0)
    private void wynnchayuan$options(CallbackInfo ci) {
        FontSwap.optionsChanged();
    }
}
