package com.wynnchayuan.translate;

import com.wynnchayuan.capture.GlyphSplitter;
import com.wynntils.core.text.PartStyle;
import com.wynntils.core.text.StyledTextPart;
import com.wynntils.core.text.type.StyleType;
import net.minecraft.network.chat.Style;

import java.util.List;
import java.util.Objects;

final class PhraseRuns {

    private PhraseRuns() {}

    private enum Kind { TEXT, GLYPH, OFFSET }

    static boolean[] wordsOfLongerName(List<StyledTextPart> parts) {
        int n = parts.size();
        String[] texts = new String[n];
        Style[] styles = new Style[n];
        Kind[] kinds = new Kind[n];
        int[] starts = new int[n + 1];
        StringBuilder flat = new StringBuilder();
        for (int i = 0; i < n; i++) {
            StyledTextPart part = parts.get(i);
            String raw = part.getString(null, StyleType.NONE);
            PartStyle ps = part.getPartStyle();
            texts[i] = raw;
            styles[i] = ps == null ? Style.EMPTY : ps.getStyle();
            kinds[i] = raw.isEmpty() ? Kind.TEXT
                    : SpaceRuns.isAdjustableSpace(styles[i], raw) ? Kind.OFFSET
                    : GlyphSplitter.isGlyphPart(part) ? Kind.GLYPH
                    : Kind.TEXT;
            starts[i] = flat.length();
            flat.append(raw);
        }
        starts[n] = flat.length();
        int[] owner = new int[flat.length()];
        for (int i = 0; i < n; i++) {
            for (int at = starts[i]; at < starts[i + 1]; at++) {
                owner[at] = i;
            }
        }
        boolean[] out = new boolean[n];
        Scan scan = new Scan(flat, owner, kinds, styles);
        for (int i = 0; i < n; i++) {
            if (kinds[i] != Kind.TEXT || !hasLetter(texts[i])) {
                continue;
            }
            String text = texts[i];
            int first = 0;
            while (Character.isWhitespace(text.charAt(first))) {
                first++;
            }
            int last = text.length();
            while (Character.isWhitespace(text.charAt(last - 1))) {
                last--;
            }
            out[i] = scan.joins(i, starts[i] + first - 1, -1) || scan.joins(i, starts[i] + last, 1);
        }
        return out;
    }

    private record Scan(CharSequence flat, int[] owner, Kind[] kinds, Style[] styles) {

        boolean joins(int self, int from, int step) {
            int newlines = 0;
            int breakAt = -1;
            boolean glyph = false;
            for (int at = from; at >= 0 && at < flat.length(); at += step) {
                char c = flat.charAt(at);
                int part = owner[at];
                if (kinds[part] == Kind.OFFSET) {
                    return false;
                }
                if (kinds[part] == Kind.GLYPH) {
                    glyph = true;
                    continue;
                }
                if (c == '\n') {
                    newlines++;
                    breakAt = at;
                    continue;
                }
                if (Character.isWhitespace(c)) {
                    continue;
                }
                if (newlines > 1 || (glyph && newlines == 0) || !Character.isLetterOrDigit(c)
                        || !Objects.equals(styles[part], styles[self])) {
                    return false;
                }
                return newlines == 0 || softWrap(breakAt);
            }
            return false;
        }

        private boolean softWrap(int newline) {
            return newline > 0 && flat.charAt(newline - 1) != '\n'
                    && Character.isWhitespace(flat.charAt(newline - 1));
        }
    }

    private static boolean hasLetter(String text) {
        for (int at = 0; at < text.length(); at++) {
            if (Character.isLetter(text.charAt(at))) {
                return true;
            }
        }
        return false;
    }
}
