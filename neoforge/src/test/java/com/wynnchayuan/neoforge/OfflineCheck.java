package com.wynnchayuan.neoforge;

import net.minecraft.core.Registry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.BaseMappedRegistry;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

public final class OfflineCheck {

    private OfflineCheck() {}

    public static void main(String[] args) throws Throwable {
        if (args.length == 0) {
            throw new IllegalArgumentException("usage: OfflineCheck <check class> [args...]");
        }
        installLoader();
        Method main = Class.forName(args[0]).getMethod("main", String[].class);
        try {
            main.invoke(null, (Object) Arrays.copyOfRange(args, 1, args.length));
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static synchronized void registerFluidTypes() {
        WritableRegistry root = (WritableRegistry) BuiltInRegistries.REGISTRY;
        if (root.containsKey(NeoForgeRegistries.Keys.FLUID_TYPES.identifier())) {
            return;
        }
        try {
            Method unfreeze = BaseMappedRegistry.class.getDeclaredMethod("unfreeze", boolean.class);
            unfreeze.setAccessible(true);
            unfreeze.invoke(root, false);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot unfreeze the root registry", e);
        }
        root.register(NeoForgeRegistries.Keys.FLUID_TYPES, NeoForgeRegistries.FLUID_TYPES, RegistrationInfo.BUILT_IN);
        Registry.register(NeoForgeRegistries.FLUID_TYPES, Identifier.withDefaultNamespace("empty"),
                new FluidType(FluidType.Properties.create()));
        NeoForgeRegistries.FLUID_TYPES.freeze();
        root.freeze();
    }

    private static void installLoader() throws ReflectiveOperationException {
        if (FMLLoader.getCurrentOrNull() != null) {
            return;
        }
        Constructor<FMLLoader> constructor = FMLLoader.class.getDeclaredConstructor(
                ClassLoader.class, String[].class, Dist.class, boolean.class, Path.class);
        constructor.setAccessible(true);
        FMLLoader loader = constructor.newInstance(OfflineCheck.class.getClassLoader(), new String[0], Dist.CLIENT,
                true, Path.of("").toAbsolutePath());
        Field mods = FMLLoader.class.getDeclaredField("loadingModList");
        mods.setAccessible(true);
        mods.set(loader, LoadingModList.of(List.of(), List.of(), List.of(), List.of(), List.of(), Map.of()));
    }
}
