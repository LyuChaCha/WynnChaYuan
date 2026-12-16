package com.wynnchayuan.platform;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.service.MixinService;

public final class MixinTargets {

    private MixinTargets() {}

    // 用 MixinService 讀位元組：Class.forName 提前載入會套不到 mixin
    public static boolean present(String targetClassName) {
        try {
            ClassNode node = MixinService.getService().getBytecodeProvider()
                    .getClassNode(targetClassName.replace('.', '/'));
            return node != null;
        } catch (Throwable t) {
            System.out.println("[WynnChaYuan] 找不到 " + targetClassName
                    + "，跳過接到它上面的那一塊（沒裝那個模組或它改版了；其餘功能照常）");
            return false;
        }
    }
}
