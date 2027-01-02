package com.wynnchayuan.capture;

import net.minecraft.core.Position;
import net.minecraft.world.phys.Vec3;

import static com.wynnchayuan.Check.check;
import static com.wynnchayuan.Check.failures;

public final class TerritoryLookupTest {

    public record Named(String getName) {}

    public static final class Before4221 {
        public Named getTerritoryProfileForPosition(Position position) {
            return position.x() > 0 ? new Named("Ragni") : null;
        }
    }

    public static final class Since4221 {
        public Named getApiTerritoryInfoForPosition(Position position) {
            return position.x() > 0 ? new Named("Detlas") : null;
        }
    }

    public static void main(String[] args) {
        Vec3 inside = new Vec3(1, 0, 0);
        Vec3 outside = new Vec3(-1, 0, 0);
        check("★ 4.2.20 以前的方法名", "Ragni".equals(TerritoryLookup.nameAt(new Before4221(), inside)));
        check("★ 4.2.21 以後的方法名", "Detlas".equals(TerritoryLookup.nameAt(new Since4221(), inside)));
        check("不在任何領地裡", TerritoryLookup.nameAt(new Since4221(), outside) == null);
        check("兩個方法都沒有的版本不丟例外", TerritoryLookup.nameAt(new Object(), inside) == null);
        System.out.println(failures == 0 ? "地區查詢：全部通過" : "地區查詢：" + failures + " 項失敗");
        System.exit(failures == 0 ? 0 : 1);
    }
}
