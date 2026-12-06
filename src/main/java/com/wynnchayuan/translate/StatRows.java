package com.wynnchayuan.translate;

import com.wynnchayuan.capture.GlyphSplitter;
import com.wynnchayuan.capture.LineParts;
import com.wynntils.core.text.StyledText;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

public final class StatRows {

    private StatRows() {}

    public static boolean isStat(StyledText line, TranslationStore store) {
        if (line == null || store == null) {
            return false;
        }
        return isStat(LineParts.of(line).template(), store);
    }

    static boolean isStat(String template, TranslationStore store) {
        if (template == null || !GlyphSplitter.hasLetter(template)) {
            return false;
        }
        boolean valued = template.contains(GlyphSplitter.NUMBER_PLACEHOLDER);
        if (valued && wholeRowLabel(template, store)) {
            return true;
        }
        List<String> words = words(template);
        if (words.isEmpty() || !store.isStatLabel(withoutUnit(words.get(0), store))) {
            return false;
        }
        List<String> rest = words.subList(1, words.size());
        if (valued) {
            return rest.stream().allMatch(word -> valueWord(word, store));
        }
        return rest.size() == 1 && store.isStatLabel(rest.get(0));
    }

    private static boolean wholeRowLabel(String template, TranslationStore store) {
        String body = template.strip();
        while (body.startsWith(GlyphSplitter.GLYPH_PLACEHOLDER)) {
            body = body.substring(GlyphSplitter.GLYPH_PLACEHOLDER.length()).strip();
        }
        return store.isStatLabel(template.strip()) || store.isStatLabel(body);
    }

    private static List<String> words(String template) {
        return Arrays.stream(SLOT.split(template))
                .map(StatRows::trimmed)
                .filter(GlyphSplitter::hasLetter)
                .toList();
    }

    private static boolean valueWord(String word, TranslationStore store) {
        return store.isStatLabel(word)
                || TemplateLookup.isConnectorWord(word)
                || store.isStatLabel(GlyphSplitter.NUMBER_PLACEHOLDER + word)
                || store.isStatLabel(GlyphSplitter.NUMBER_PLACEHOLDER + " " + word)
                || isUnit(word);
    }

    private static String withoutUnit(String word, TranslationStore store) {
        if (store.isStatLabel(word)) {
            return word;
        }
        int space = word.indexOf(' ');
        return space > 0 && isUnit(word.substring(0, space))
                ? word.substring(space + 1).strip() : word;
    }

    private static boolean isUnit(String word) {
        return word.length() <= MAX_UNIT && word.chars().allMatch(Character::isLetter);
    }

    private static String trimmed(String run) {
        int start = 0;
        int end = run.length();
        while (start < end && junk(run.codePointAt(start))) {
            start += Character.charCount(run.codePointAt(start));
        }
        while (end > start && junk(run.codePointBefore(end))) {
            end -= Character.charCount(run.codePointBefore(end));
        }
        return run.substring(start, end);
    }

    private static boolean junk(int cp) {
        if (cp == INDENT || BULLETS.indexOf(cp) >= 0 || TemplateLookup.isDecoration(cp)
                || GlyphSplitter.isGlyphCodePoint(cp)
                || Character.getType(cp) == Character.PRIVATE_USE) {
            return true;
        }
        return Character.isBmpCodePoint(cp) && TemplateLookup.isValueChar((char) cp);
    }

    private static final Pattern SLOT = Pattern.compile("\\{[^}]*}");

    private static final String BULLETS = "-–—•*";

    private static final char INDENT = 'À';

    private static final int MAX_UNIT = 2;
}
