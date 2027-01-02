package com.wynnchayuan.mcmixin;

import com.wynnchayuan.render.WynntilsText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// 領地的 label 是公會縮寫，不能查表
@Mixin(targets = "com.wynntils.services.mapdata.MapFeatureRenderer", remap = false)
public abstract class MapAreaTextMixin {

    @Inject(method = "extractMapArea", at = @At("HEAD"), remap = false, require = 0)
    private static void wynnchayuan$hold(CallbackInfo ci) {
        WynntilsText.holdRawText(true);
    }

    @Inject(method = "extractMapArea", at = @At("RETURN"), remap = false, require = 0)
    private static void wynnchayuan$release(CallbackInfo ci) {
        WynntilsText.holdRawText(false);
    }
}
