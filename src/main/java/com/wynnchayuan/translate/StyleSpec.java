package com.wynnchayuan.translate;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

public final class StyleSpec {

    private StyleSpec() {}

    public static Style parse(String spec, Style base) {
        Style out = base;
        for (String part : spec.split("\\+")) {
            String one = part.strip();
            if (one.startsWith("#")) {
                try {
                    out = out.withColor(TextColor.fromRgb(Integer.parseInt(one.substring(1), 16)));
                } catch (NumberFormatException e) {
                    return null;
                }
                continue;
            }
            ChatFormatting named = LegacyFormat.byName(one);
            if (named == null || named == ChatFormatting.RESET) {
                return null;
            }
            out = out.applyFormat(named);
        }
        return out;
    }

    public static String of(Style look) {
        StringBuilder out = new StringBuilder();
        TextColor colour = look.getColor();
        if (colour != null) {
            out.append(String.format("#%06X", colour.getValue() & 0xFFFFFF));
        }
        flag(out, look.isBold(), ChatFormatting.BOLD);
        flag(out, look.isItalic(), ChatFormatting.ITALIC);
        flag(out, look.isUnderlined(), ChatFormatting.UNDERLINE);
        flag(out, look.isStrikethrough(), ChatFormatting.STRIKETHROUGH);
        flag(out, look.isObfuscated(), ChatFormatting.OBFUSCATED);
        return out.toString();
    }

    private static void flag(StringBuilder out, boolean on, ChatFormatting format) {
        if (!on) {
            return;
        }
        if (!out.isEmpty()) {
            out.append('+');
        }
        out.append(LegacyFormat.name(format));
    }
}
