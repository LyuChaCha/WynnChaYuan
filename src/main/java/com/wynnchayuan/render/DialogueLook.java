package com.wynnchayuan.render;

import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

final class DialogueLook {

    private DialogueLook() {}

    private static final String TEXT = "hud/dialogue/text/";

    private static final String PLAIN = "wynncraft";

    private static final Set<String> SCRIPTS = Set.of("high_gavellian", "wynnic", "old_fruman");

    static Style of(Style seg) {
        Style style = seg == null ? Style.EMPTY : seg;
        return flags(Style.EMPTY.withColor(style.getColor()),
                style.isBold(), style.isItalic(), style.isUnderlined(),
                style.isStrikethrough(), style.isObfuscated())
                .withFont(lookFont(style, script(style)));
    }

    static Style shared(List<Style> segs, TextColor colour) {
        boolean bold = !segs.isEmpty();
        boolean italic = bold;
        boolean underlined = bold;
        boolean struck = bold;
        boolean obfuscated = bold;
        String script = segs.isEmpty() ? null : script(segs.get(0));
        Style sample = segs.isEmpty() ? null : segs.get(0);
        for (Style seg : segs) {
            bold &= seg.isBold();
            italic &= seg.isItalic();
            underlined &= seg.isUnderlined();
            struck &= seg.isStrikethrough();
            obfuscated &= seg.isObfuscated();
            if (!Objects.equals(script, script(seg))) {
                script = null;
            }
        }
        for (Style seg : segs) {
            if (Objects.equals(script, script(seg))) {
                sample = seg;
                break;
            }
        }
        return flags(Style.EMPTY.withColor(colour), bold, italic, underlined, struck, obfuscated)
                .withFont(sample == null ? null : lookFont(sample, script));
    }

    private static Style flags(Style style, boolean bold, boolean italic, boolean underlined,
                               boolean struck, boolean obfuscated) {
        return style.withBold(bold).withItalic(italic).withUnderlined(underlined)
                .withStrikethrough(struck).withObfuscated(obfuscated);
    }

    private static FontDescription lookFont(Style seg, String script) {
        Identifier id = id(seg);
        String slot = slot(id);
        if (slot == null) {
            return null;
        }
        return dialogueFont(id.getNamespace(), script == null ? PLAIN : script, slot);
    }

    static Style onto(Style row, Style look) {
        if (look == null) {
            return row;
        }
        Style out = look.applyTo(row);
        Identifier rowId = id(row);
        Identifier lookId = id(look);
        String slot = slot(rowId);
        String family = family(lookId);
        if (slot == null || family == null) {
            return out;
        }
        return out.withFont(dialogueFont(rowId.getNamespace(), family, slot));
    }

    static boolean same(Style a, Style b) {
        return ShaderColours.same(a.getColor(), b.getColor())
                && a.isBold() == b.isBold() && a.isItalic() == b.isItalic()
                && a.isUnderlined() == b.isUnderlined()
                && a.isStrikethrough() == b.isStrikethrough()
                && a.isObfuscated() == b.isObfuscated()
                && Objects.equals(script(a), script(b));
    }

    static boolean sameAll(List<Style> a, List<Style> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            if (!same(a.get(i), b.get(i))) {
                return false;
            }
        }
        return true;
    }

    static String script(Style style) {
        String family = family(id(style));
        return family != null && SCRIPTS.contains(family) ? family : null;
    }

    static boolean isScript(Style style) {
        return script(style) != null;
    }

    static boolean isScriptFont(String font) {
        return font != null && SCRIPTS.stream().anyMatch(name -> font.contains(TEXT + name + "/"));
    }

    static List<String> scriptRuns(String text, Style style) {
        String font = DialogueFonts.fontOf(style);
        if (!isScript(style) || DialogueFonts.drawable(text, font)) {
            return List.of(text);
        }
        List<String> out = new ArrayList<>();
        int from = 0;
        boolean drawn = false;
        int i = 0;
        while (i < text.length()) {
            int cp = text.codePointAt(i);
            boolean now = DialogueFonts.drawable(new String(Character.toChars(cp)), font);
            if (i > from && now != drawn) {
                out.add(text.substring(from, i));
                from = i;
            }
            drawn = now;
            i += Character.charCount(cp);
        }
        if (from < text.length()) {
            out.add(text.substring(from));
        }
        return out;
    }

    static FontDescription panelFont(String script) {
        return new FontDescription.Resource(Identifier.withDefaultNamespace("language/" + script));
    }

    private static FontDescription dialogueFont(String namespace, String family, String slot) {
        return new FontDescription.Resource(
                Identifier.fromNamespaceAndPath(namespace, TEXT + family + "/" + slot));
    }

    private static Identifier id(Style style) {
        return style != null && style.getFont() instanceof FontDescription.Resource r
                ? r.id() : null;
    }

    private static String family(Identifier id) {
        String path = id == null ? null : id.getPath();
        if (path == null || !path.startsWith(TEXT)) {
            return null;
        }
        int slash = path.indexOf('/', TEXT.length());
        return slash < 0 ? null : path.substring(TEXT.length(), slash);
    }

    private static String slot(Identifier id) {
        if (family(id) == null) {
            return null;
        }
        String path = id.getPath();
        return path.substring(path.lastIndexOf('/') + 1);
    }
}
