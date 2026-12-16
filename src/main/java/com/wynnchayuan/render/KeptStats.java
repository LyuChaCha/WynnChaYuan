package com.wynnchayuan.render;

import com.wynnchayuan.game.Game;
import com.wynnchayuan.translate.ErrorDebug;
import com.wynnchayuan.translate.LineTranslator;
import com.wynnchayuan.translate.StatRows;
import com.wynnchayuan.translate.TranslationStore;
import com.wynntils.core.text.StyledText;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class KeptStats {

    private KeptStats() {}

    public static boolean[] of(List<StyledText> styled, TranslationStore store) {
        boolean[] kept = new boolean[styled.size()];
        if (!store.statsOriginal()) {
            return kept;
        }
        try {
            List<String> plain = styled.stream().map(TooltipShape::plainRow).toList();
            for (int k = 0; k < styled.size(); k++) {
                String prev = k > 0 ? plain.get(k - 1) : "";
                String next = k + 1 < plain.size() ? plain.get(k + 1) : "";
                kept[k] = !TooltipShape.continues(prev, plain.get(k))
                        && !TooltipShape.continues(plain.get(k), next)
                        && StatRows.isStat(styled.get(k), store);
            }
        } catch (RuntimeException e) {
            ErrorDebug.note("KeptStats#of", null, e);
            return new boolean[styled.size()];
        }
        return kept;
    }

    static List<Component> restore(List<StyledText> original, List<Component> translated,
                                   boolean[] kept) {
        if (translated == null || translated.size() != original.size()) {
            return translated;
        }
        for (int k = 0; k < original.size(); k++) {
            if (original.get(k).getStringWithoutFormatting().isBlank()
                    != translated.get(k).getString().isBlank()) {
                return translated;
            }
        }
        List<Component> out = new ArrayList<>(translated);
        for (int k = 0; k < out.size(); k++) {
            String was = original.get(k).getStringWithoutFormatting();
            if (kept[k] && sameRow(was, out.get(k).getString())) {
                out.set(k, LineTranslator.untranslated(original.get(k)));
            }
        }
        return out;
    }

    public static Component inLabel(StyledText label, Component translated, TranslationStore store) {
        if (translated == null || label == null || !store.statsOriginal()) {
            return translated;
        }
        try {
            List<Component> rows = rows(label.getComponent());
            List<StyledText> original = rows.stream().map(StyledText::fromComponent).toList();
            boolean[] kept = of(original, store);
            if (original.size() == 1) {
                return kept[0] ? null : translated;
            }
            List<Component> made = rows(translated);
            if (made.size() != original.size()) {
                return translated;
            }
            List<Component> restored = restore(original, made, kept);
            return sameObjects(restored, made) ? translated : joined(restored);
        } catch (RuntimeException e) {
            ErrorDebug.note("KeptStats#inLabel", label.getString(), e);
            return translated;
        }
    }

    private static boolean sameObjects(List<Component> a, List<Component> b) {
        for (int k = 0; k < a.size(); k++) {
            if (a.get(k) != b.get(k)) {
                return false;
            }
        }
        return true;
    }

    private static boolean sameRow(String original, String translated) {
        if (translated.isBlank()) {
            return false;
        }
        List<String> want = numbers(original);
        return !want.isEmpty() && want.equals(numbers(translated));
    }

    private static List<String> numbers(String text) {
        List<String> out = new ArrayList<>();
        Matcher m = NUMBER.matcher(text);
        while (m.find()) {
            out.add(m.group());
        }
        return out;
    }

    private static final Pattern NUMBER = Pattern.compile("\\d+(?:[.,]\\d+)*");

    private static List<Component> rows(Component whole) {
        List<Component> out = new ArrayList<>();
        MutableComponent[] row = {Component.empty()};
        Game.get().visit(whole, (style, text) -> {
            int from = 0;
            for (int nl = text.indexOf('\n'); nl >= 0; nl = text.indexOf('\n', from)) {
                if (nl > from) {
                    row[0].append(Component.literal(text.substring(from, nl)).withStyle(style));
                }
                out.add(row[0]);
                row[0] = Component.empty();
                from = nl + 1;
            }
            if (from < text.length()) {
                row[0].append(Component.literal(text.substring(from)).withStyle(style));
            }
            return Optional.empty();
        }, Style.EMPTY);
        out.add(row[0]);
        return out;
    }

    private static Component joined(List<Component> rows) {
        MutableComponent out = Component.empty();
        for (int k = 0; k < rows.size(); k++) {
            if (k > 0) {
                out.append(Component.literal("\n"));
            }
            out.append(rows.get(k));
        }
        return out;
    }
}
