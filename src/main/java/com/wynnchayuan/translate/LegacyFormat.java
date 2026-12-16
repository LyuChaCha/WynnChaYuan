package com.wynnchayuan.translate;

import net.minecraft.ChatFormatting;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class LegacyFormat {

    private static final Map<String, ChatFormatting> BY_NAME = Arrays.stream(ChatFormatting.values())
            .collect(Collectors.toUnmodifiableMap(f -> clean(f.name()), Function.identity()));

    private LegacyFormat() {}

    public static ChatFormatting byName(String name) {
        return name == null ? null : BY_NAME.get(clean(name));
    }

    public static String name(ChatFormatting format) {
        return format.name().toLowerCase(Locale.ROOT);
    }

    private static String clean(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
    }
}
