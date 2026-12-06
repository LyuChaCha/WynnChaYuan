package com.wynnchayuan.client;

import static com.wynnchayuan.Check.check;
import static com.wynnchayuan.Check.failures;

public final class KeyHoldTest {

    public static void main(String[] args) {
        Object world = null;
        Object inventory = new Object();
        Object chest = new Object();

        KeyHold key = new KeyHold();
        check("★ 按下去就隱藏", key.press(world, false) && key.down());
        check("前置、後置、tick 同一下只算一次", !key.press(world, false));
        check("★ 還按著就維持隱藏", !key.settle(true, true, world, false) && key.down());
        check("★ 放開就恢復", key.settle(false, true, world, false) && !key.down());
        check("放開後再按一次照樣隱藏", key.press(world, false) && key.down());
        key.settle(false, true, world, false);

        key = new KeyHold();
        check("背包裡按住也有效", key.press(inventory, false) && key.down());
        check("同一個背包畫面按著不放，維持隱藏", !key.settle(true, true, inventory, false) && key.down());
        check("★ 換畫面就算放開", key.settle(true, true, chest, false) && !key.down());
        check("★ 換畫面後還按著，不會自己再藏起來", !key.press(chest, false) && !key.down());
        key.settle(true, true, chest, false);
        check("鍵一直沒放，tick 也不會重新藏", !key.down());
        key.settle(false, true, chest, false);
        check("放開再按，新畫面照樣能藏", key.press(chest, false) && key.down());
        key.settle(false, true, chest, false);

        key = new KeyHold();
        key.press(world, false);
        check("★ 失去焦點（alt-tab）就算放開", key.settle(true, false, world, false) && !key.down());
        key.settle(true, true, world, false);
        check("切回來時鍵還被當成按著，也不會自己藏", !key.down() && !key.press(world, false));
        key.settle(false, true, world, false);

        key = new KeyHold();
        key.press(world, false);
        check("★ 打開聊天就算放開", key.settle(true, true, chest, true) && !key.down());

        key = new KeyHold();
        key.press(inventory, false);
        check("★ 點進搜尋框開始打字就算放開", key.settle(true, true, inventory, true) && !key.down());

        key = new KeyHold();
        check("★ 打字時按下去不觸發", !key.press(chest, true) && !key.down());
        key.settle(true, true, chest, true);
        check("打字時按著不放也不觸發", !key.down());
        key.settle(false, true, chest, false);
        check("打完字再按就有效", key.press(chest, false) && key.down());

        key = new KeyHold();
        key.press(world, false);
        check("tick 之前就放開的快速點一下，下一次 tick 就恢復", key.settle(false, true, world, false) && !key.down());
        check("沒藏的時候 settle 不會回報放開", !key.settle(false, true, world, false));

        System.out.println(failures == 0 ? "KeyHold: 全部通過" : "KeyHold: " + failures + " 項失敗");
        if (failures > 0) {
            System.exit(1);
        }
    }
}
