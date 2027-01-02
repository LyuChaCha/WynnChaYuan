package com.wynnchayuan.mcmixin;

import com.wynnchayuan.render.WynntilsText;
import com.wynntils.services.mapdata.attributes.resolving.ResolvedMapAttributes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

// 底框寬度也是量 label()，兩處要一起換
@Mixin(targets = "com.wynntils.features.map.WorldMarkersFeature", remap = false)
public abstract class WorldMarkerTextMixin {

    @Redirect(method = "onExtractHotbarRenderStatePre",
              at = @At(value = "INVOKE",
                       target = "Lcom/wynntils/services/mapdata/attributes/resolving/ResolvedMapAttributes;"
                               + "label()Ljava/lang/String;"),
              remap = false)
    private String wynnchayuan$translate(ResolvedMapAttributes attributes) {
        return WynntilsText.marker(attributes.label());
    }
}
