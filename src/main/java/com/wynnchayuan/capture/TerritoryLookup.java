package com.wynnchayuan.capture;

import net.minecraft.core.Position;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

public final class TerritoryLookup {

    // Wynntils 4.2.21 起 getTerritoryProfileForPosition 改成 getApiTerritoryInfoForPosition
    private static final List<String> NAMES =
            List.of("getApiTerritoryInfoForPosition", "getTerritoryProfileForPosition");

    private static final ConcurrentMap<Class<?>, Optional<Method>> FOUND = new ConcurrentHashMap<>();

    private TerritoryLookup() {}

    public static String nameAt(Object model, Position position) {
        Method lookup = FOUND.computeIfAbsent(model.getClass(), TerritoryLookup::find).orElse(null);
        if (lookup == null) {
            return null;
        }
        try {
            Object here = lookup.invoke(model, position);
            return here == null ? null : (String) here.getClass().getMethod("getName").invoke(here);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Optional<Method> find(Class<?> model) {
        for (String name : NAMES) {
            try {
                return Optional.of(model.getMethod(name, Position.class));
            } catch (NoSuchMethodException e) {
                continue;
            }
        }
        return Optional.empty();
    }
}
