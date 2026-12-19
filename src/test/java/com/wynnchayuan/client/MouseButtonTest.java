package com.wynnchayuan.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.wynnchayuan.client.ui.Surface;
import com.wynnchayuan.game.Game;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

import static com.wynnchayuan.Check.check;
import static com.wynnchayuan.Check.failures;

public final class MouseButtonTest {

    public static void main(String[] args) {
        String line = Game.get().line();

        check(line + "：左鍵進介面是左鍵", surface(InputConstants.MOUSE_BUTTON_LEFT) == Surface.MOUSE_LEFT);
        check(line + "：右鍵進介面是右鍵", surface(InputConstants.MOUSE_BUTTON_RIGHT) == Surface.MOUSE_RIGHT);
        check(line + "：中鍵進介面是中鍵", surface(InputConstants.MOUSE_BUTTON_MIDDLE) == Surface.MOUSE_MIDDLE);
        for (int side : new int[] {InputConstants.MOUSE_BUTTON_4, InputConstants.MOUSE_BUTTON_5}) {
            int got = surface(side);
            check(line + "：側鍵 " + side + " 不會被當成左右鍵",
                    got != Surface.MOUSE_LEFT && got != Surface.MOUSE_RIGHT);
        }

        System.out.println(failures == 0 ? "\n滑鼠鍵編號（" + line + "）：全部通過"
                : "\n滑鼠鍵編號（" + line + "）：" + failures + " 項失敗");
        System.exit(failures == 0 ? 0 : 1);
    }

    private static int surface(int button) {
        return Game.get().surfaceButton(new MouseButtonEvent(10, 10, new MouseButtonInfo(button, 0)));
    }
}
