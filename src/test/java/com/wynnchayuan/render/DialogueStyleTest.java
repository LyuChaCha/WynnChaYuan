package com.wynnchayuan.render;

import com.wynnchayuan.ModConfig;
import com.wynnchayuan.WynnChaYuan;
import com.wynnchayuan.capture.GlyphSplitter;
import com.wynnchayuan.game.Game;
import com.wynnchayuan.translate.LineTranslator;
import com.wynnchayuan.translate.TranslationStore;
import com.wynntils.core.text.StyledText;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.wynnchayuan.Check.check;
import static com.wynnchayuan.Check.failures;

public final class DialogueStyleTest {

    private static final TextColor BODY = TextColor.fromRgb(0xE0D4C0);
    private static final TextColor ITEM = TextColor.fromRgb(0x55FFFF);
    private static final TextColor CURSE = TextColor.fromRgb(0xAA00AA);

    private static final String TOME = "You must find the Ancient Tome quickly.";
    private static final String TOME_DST = "你必須快點找到{c2}古老之書{/}。";

    private static final String CURSED = "The word is xyzzy, nothing more.";
    private static final String CURSED_DST = "那個詞是{c2}xyzzy{/}，僅此而已。";

    private static final String SPELL = "Hear the Gavellian Spell before dawn.";
    private static final String SPELL_DST = "天亮之前聽聽 Gavellian Spell 吧。";

    private static final String SHOUT = "Lari shouts cosain at you.";
    private static final String SHOUT_DST = "拉莉對你大喊 cosain！";

    private static final String CHANT = "lion an corp seo leis an saol aris!!";
    private static final String CHANT_DST = "lion an corp seo leis an saol aris！！";

    private static final String LEAD = "cosain means protect, little one.";
    private static final String LEAD_DST = "cosain 是保護的意思，Tasim。";

    public static void main(String[] args) throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        DialogueLayout.widthForTest = DialogueStyleTest::realWidth;
        DialogueLayout.componentWidthForTest = DialogueStyleTest::advance;
        setConfig(new ModConfig(Files.createTempDirectory("wynnchayuan-style")
                .resolve("config.json")));

        TranslationStore store = store(
                json(TOME) + ": " + json(TOME_DST) + ",\n "
                + json(CURSED) + ": " + json(CURSED_DST) + ",\n "
                + json(SPELL) + ": " + json(SPELL_DST) + ",\n "
                + json(SHOUT) + ": " + json(SHOUT_DST) + ",\n "
                + json(CHANT) + ": " + json(CHANT_DST) + ",\n "
                + json(LEAD) + ": " + json(LEAD_DST));

        slotCarriesStyle(store);
        boldKeepsFrame(store);
        slotCarriesObfuscated(store);
        keptVerbatim(store);
        scriptInMiddle(store);
        wholeScript(store);
        scriptLeads(store);
        typingWholeScript(store);
        typingScriptInMiddle(store);
        typingSlot(store);
        panelSlot(store);
        panelVerbatim(store);
        panelScript(store);
        tooltipSlot();

        System.out.println(failures == 0 ? "\n對話樣式：全部通過"
                : "\n對話樣式：" + failures + " 項失敗");
        System.exit(failures == 0 ? 0 : 1);
    }

    private record Seg(String text, Style style) {}

    private static Style plain(int row) {
        return font("hud/dialogue/text/wynncraft/body_" + row);
    }

    private static Style gavel(int row) {
        return font("hud/dialogue/text/high_gavellian/body_" + row);
    }

    private static List<List<Seg>> tomeRows() {
        return List.of(List.of(
                new Seg("You must find the ", plain(0).withColor(BODY)),
                new Seg("Ancient Tome", plain(0).withColor(ITEM).withBold(true).withItalic(true)),
                new Seg(" quickly.", plain(0).withColor(BODY))));
    }

    private static List<List<Seg>> cursedRows() {
        return List.of(List.of(
                new Seg("The word is ", plain(0).withColor(BODY)),
                new Seg("xyzzy", plain(0).withColor(CURSE).withObfuscated(true)),
                new Seg(", nothing more.", plain(0).withColor(BODY))));
    }

    private static List<List<Seg>> spellRows() {
        return List.of(List.of(
                new Seg("Hear the ", plain(0).withColor(BODY)),
                new Seg("Gavellian Spell", plain(0).withColor(BODY).withBold(true)),
                new Seg(" before dawn.", plain(0).withColor(BODY))));
    }

    private static List<List<Seg>> shoutRows() {
        return List.of(List.of(
                new Seg("Lari shouts ", plain(0).withColor(BODY)),
                new Seg("cosain", gavel(0).withColor(BODY)),
                new Seg(" at you.", plain(0).withColor(BODY))));
    }

    private static List<List<Seg>> chantRows() {
        return List.of(
                List.of(new Seg("lion an corp seo leis an saol", gavel(0).withColor(BODY))),
                List.of(new Seg("aris!!", gavel(1).withColor(BODY))));
    }

    private static List<List<Seg>> leadRows() {
        return List.of(List.of(
                new Seg("cosain", gavel(0).withColor(BODY)),
                new Seg(" means protect, little one.", plain(0).withColor(BODY))));
    }

    private static Component settle(List<List<Seg>> rows, TranslationStore store) {
        DialogueTyping.forget();
        DialogueIcons.forget();
        Component frame = message(rows, length(rows));
        Component out = null;
        for (int again = 0; again < 12; again++) {
            DialogueIcons.note(frame);
            out = DialogueRewriter.rewrite(frame, store);
        }
        return out;
    }

    private static void slotCarriesStyle(TranslationStore store) {
        Component out = settle(tomeRows(), store);
        check("就地 {c2}：翻得出來", out != null);
        Style style = styleAt(out, "古老之書");
        check("就地 {c2}：顏色照舊", style != null && ITEM.equals(style.getColor()));
        check("★ 就地 {c2}：粗體跟著帶回來", style != null && style.isBold());
        check("★ 就地 {c2}：斜體跟著帶回來", style != null && style.isItalic());
        Style rest = styleAt(out, "你必須快點找到");
        check("就地 {c2}：其他字不會被染成粗斜體",
                rest != null && !rest.isBold() && !rest.isItalic());
    }

    private static void boldKeepsFrame(TranslationStore store) {
        for (List<List<Seg>> rows : List.of(tomeRows(), spellRows(), shoutRows(), chantRows())) {
            Component in = message(rows, length(rows));
            Component out = settle(rows, store);
            check("加粗、換字型之後整列的總寬不變（名牌與外框不會被推走）："
                    + advance(in) + " → " + (out == null ? "null" : advance(out)),
                    out != null && advance(out) == advance(in));
        }
    }

    private static void slotCarriesObfuscated(TranslationStore store) {
        Component out = settle(cursedRows(), store);
        Style style = styleAt(out, "xyzzy");
        check("★ 就地 {c2}：亂碼樣式跟著帶回來", style != null && style.isObfuscated());
        Style rest = styleAt(out, "那個詞是");
        check("就地 {c2}：其他字不亂碼", rest != null && !rest.isObfuscated());
    }

    private static void keptVerbatim(TranslationStore store) {
        Component out = settle(spellRows(), store);
        Style style = styleAt(out, "Gavellian Spell");
        check("★ 就地：原文照抄的粗體段仍是粗體", style != null && style.isBold());
        Style rest = styleAt(out, "天亮之前聽聽");
        check("就地：照抄段以外不粗", rest != null && !rest.isBold());
    }

    private static void scriptInMiddle(TranslationStore store) {
        Component out = settle(shoutRows(), store);
        check("就地 Gavellian：翻得出來", out != null);
        check("★ 就地 Gavellian：照抄的 cosain 仍是 Gavellian 字型",
                family(styleAt(out, "cosain")).equals("high_gavellian"));
        check("就地 Gavellian：中文不用 Gavellian 字型",
                !family(styleAt(out, "拉莉對你大喊")).equals("high_gavellian"));
    }

    private static void wholeScript(TranslationStore store) {
        Component out = settle(chantRows(), store);
        check("整句 Gavellian：翻得出來", out != null);
        String latin = latinOutside(out, "high_gavellian");
        check("★ 整句 Gavellian：每個英文字母都用 Gavellian 字型（漏掉：" + latin + "）",
                out != null && latin.isEmpty());
        Style bang = styleAt(out, "！");
        check("整句 Gavellian：全形驚嘆號畫得出來（不用 Gavellian 字型）",
                bang != null && !family(bang).equals("high_gavellian"));
        check("整句 Gavellian：字一個都沒少", squeezed(bodyText(out)).equals(squeezed(CHANT_DST)));
    }

    private static void scriptLeads(TranslationStore store) {
        Component out = settle(leadRows(), store);
        check("開頭是 Gavellian：cosain 用 Gavellian 字型",
                family(styleAt(out, "cosain")).equals("high_gavellian"));
        check("開頭是 Gavellian：後面的英文名字不會被染成 Gavellian",
                !family(styleAt(out, "Tasim")).equals("high_gavellian"));
    }

    private static void typingWholeScript(TranslationStore store) {
        DialogueTyping.forget();
        DialogueIcons.forget();
        List<List<Seg>> rows = chantRows();
        int total = length(rows);
        String flicker = null;
        Component last = null;
        for (int at = 1; at <= total + 12; at++) {
            Component frame = message(rows, Math.min(at, total));
            DialogueIcons.note(frame);
            Component out = DialogueRewriter.rewrite(frame, store);
            if (out == null) {
                continue;
            }
            String latin = latinOutside(out, "high_gavellian");
            if (!latin.isEmpty() && flicker == null) {
                flicker = "第 " + at + " 幀：" + latin;
            }
            last = out;
        }
        check("逐字整句 Gavellian：沒有任何一幀露出英文字型" + (flicker == null ? "" : "（" + flicker + "）"),
                flicker == null);
        check("逐字整句 Gavellian：打完字一個都沒少", last != null && squeezed(bodyText(last)).equals(squeezed(CHANT_DST)));
    }

    private static void typingScriptInMiddle(TranslationStore store) {
        DialogueTyping.forget();
        DialogueIcons.forget();
        List<List<Seg>> rows = shoutRows();
        int total = length(rows);
        int most = 0;
        String retreat = null;
        Component last = null;
        for (int at = 1; at <= total + 12; at++) {
            Component frame = message(rows, Math.min(at, total));
            DialogueIcons.note(frame);
            Component out = DialogueRewriter.rewrite(frame, store);
            if (out == null) {
                continue;
            }
            int inked = countIn(out, "high_gavellian");
            if (inked < most && retreat == null) {
                retreat = "第 " + at + " 幀：" + inked + " 個字，之前 " + most;
            }
            most = Math.max(most, inked);
            last = out;
        }
        check("逐字句中 Gavellian：上了 Gavellian 字型的字不會再退回去"
                + (retreat == null ? "" : "（" + retreat + "）"), retreat == null);
        check("逐字句中 Gavellian：打完 cosain 是 Gavellian",
                last != null && family(styleAt(last, "cosain")).equals("high_gavellian"));
    }

    private static void typingSlot(TranslationStore store) {
        DialogueTyping.forget();
        DialogueIcons.forget();
        List<List<Seg>> rows = tomeRows();
        int total = length(rows);
        String leaked = null;
        boolean shown = false;
        boolean flip = false;
        Component last = null;
        for (int at = 1; at <= total + 12; at++) {
            Component frame = message(rows, Math.min(at, total));
            DialogueIcons.note(frame);
            Component out = DialogueRewriter.rewrite(frame, store);
            String text = out == null ? null : bodyText(out);
            if (text != null && text.contains("{") && leaked == null) {
                leaked = "第 " + at + " 幀：" + text;
            }
            boolean chinese = text != null && text.codePoints().anyMatch(cp -> cp >= 0x3040);
            if (chinese) {
                shown = true;
            } else if (shown) {
                flip = true;
            }
            last = out;
        }
        check("逐字 {c2}：沒有畫出標記" + (leaked == null ? "" : "（" + leaked + "）"), leaked == null);
        check("逐字 {c2}：出過中文就不再掉回英文", shown && !flip);
        Style style = last == null ? null : styleAt(last, "古老之書");
        check("逐字 {c2}：打完是粗斜體", style != null && style.isBold() && style.isItalic());
    }

    private static Component panel(List<List<Seg>> rows, TranslationStore store) {
        DialogueIcons.forget();
        DialogueIcons.note(message(rows, length(rows)));
        StyledText line = DialogueIcons.line(wynntilsText(rows), store);
        DialogueOverlay.LineResult result = DialogueOverlay.translateLine(
                line, GlyphSplitter.toTemplate(line), store, true);
        return result == null ? null : result.translated();
    }

    private static void panelSlot(TranslationStore store) {
        Component out = panel(tomeRows(), store);
        check("小框 {c2}：翻得出來", out != null);
        Style style = styleAt(out, "古老之書");
        check("小框 {c2}：顏色照舊", style != null && ITEM.equals(style.getColor()));
        check("★ 小框 {c2}：粗體跟著帶回來", style != null && style.isBold());
        Component cursed = panel(cursedRows(), store);
        Style shaken = styleAt(cursed, "xyzzy");
        check("★ 小框 {c2}：亂碼樣式跟著帶回來", shaken != null && shaken.isObfuscated());
        check("小框：標記沒有畫出來", out != null && !out.getString().contains("{"));
    }

    private static void panelVerbatim(TranslationStore store) {
        Component out = panel(spellRows(), store);
        Style style = styleAt(out, "Gavellian Spell");
        check("小框：原文照抄的粗體段仍是粗體", style != null && style.isBold());
    }

    private static void panelScript(TranslationStore store) {
        Component out = panel(shoutRows(), store);
        check("★ 小框 Gavellian：照抄的 cosain 用 Gavellian 字型",
                path(styleAt(out, "cosain")).equals("language/high_gavellian"));
        check("小框 Gavellian：中文不用 Gavellian 字型",
                !path(styleAt(out, "拉莉對你大喊")).equals("language/high_gavellian"));
        Component chant = panel(chantRows(), store);
        Style letters = styleAt(chant, "lion");
        check("★ 小框整句 Gavellian：英文字母用 Gavellian 字型",
                path(letters).equals("language/high_gavellian"));
        check("小框整句 Gavellian：字一個都沒少",
                chant != null && chant.getString().equals(CHANT_DST));
    }

    private static void tooltipSlot() throws Exception {
        String src = "Grants the Ancient Tome effect.";
        TranslationStore store = store(json(src) + ": " + json("給予{c2}古老之書{/}效果。"));
        MutableComponent tooltip = Component.empty();
        tooltip.append(Component.literal("Grants the ").withStyle(Style.EMPTY.withColor(BODY)));
        tooltip.append(Component.literal("Ancient Tome").withStyle(
                Style.EMPTY.withColor(ITEM).withBold(true).withObfuscated(true)));
        tooltip.append(Component.literal(" effect.").withStyle(Style.EMPTY.withColor(BODY)));
        StyledText line = StyledText.fromComponent(tooltip);
        Component out = LineTranslator.translateKnown(line, store.lookup(src), store);
        Style style = styleAt(out, "古老之書");
        check("一般路徑 {c2}（tooltip、聊天）：本來就帶粗體與亂碼",
                style != null && style.isBold() && style.isObfuscated()
                        && ITEM.equals(style.getColor()));
    }

    private static String wynntilsText(List<List<Seg>> rows) {
        MutableComponent flat = Component.empty();
        boolean first = true;
        for (List<Seg> row : rows) {
            if (!first) {
                flat.append(Component.literal(" ").withStyle(Style.EMPTY.withColor(BODY)));
            }
            first = false;
            for (Seg seg : row) {
                Style style = seg.style().withFont(FontDescription.DEFAULT);
                flat.append(Component.literal(seg.text()).withStyle(style));
            }
        }
        return StyledText.fromComponent(flat).getString();
    }

    private static int length(List<List<Seg>> rows) {
        int n = 0;
        for (List<Seg> row : rows) {
            for (Seg seg : row) {
                n += seg.text().length();
            }
        }
        return n;
    }

    private static Component message(List<List<Seg>> rows, int typed) {
        MutableComponent out = Component.empty();
        int left = typed;
        boolean first = true;
        for (List<Seg> row : rows) {
            if (left <= 0) {
                break;
            }
            Style style = row.get(0).style();
            out.append(Component.literal(offset(first ? -116 : -230)).withStyle(style));
            first = false;
            for (Seg seg : row) {
                if (left <= 0) {
                    break;
                }
                String text = seg.text().substring(0, Math.min(left, seg.text().length()));
                left -= text.length();
                out.append(Component.literal(text).withStyle(seg.style()));
            }
        }
        out.append(Component.literal(offset(-40)).withStyle(plain(0)));
        return out;
    }

    private static String latinOutside(Component out, String family) {
        if (out == null) {
            return "(沒有輸出)";
        }
        StringBuilder missed = new StringBuilder();
        Game.get().visit(out, (style, piece) -> {
            if (!body(style)) {
                return Optional.empty();
            }
            boolean inside = family(style).equals(family);
            piece.codePoints().filter(cp -> cp < 0x80 && Character.isLetter(cp) && !inside)
                    .forEach(missed::appendCodePoint);
            return Optional.empty();
        }, Style.EMPTY);
        return missed.toString();
    }

    private static int countIn(Component out, String family) {
        int[] n = {0};
        Game.get().visit(out, (style, piece) -> {
            if (family(style).equals(family)) {
                n[0] += (int) piece.codePoints().filter(Character::isLetter).count();
            }
            return Optional.empty();
        }, Style.EMPTY);
        return n[0];
    }

    private static boolean body(Style style) {
        String path = path(style);
        return path.contains("/body_") || path.startsWith("dialogue/");
    }

    private static String squeezed(String text) {
        StringBuilder out = new StringBuilder();
        text.codePoints().filter(cp -> cp != ' ' && cp < 0xCF000).forEach(out::appendCodePoint);
        return out.toString();
    }

    private static String bodyText(Component out) {
        StringBuilder text = new StringBuilder();
        Game.get().visit(out, (style, piece) -> {
            if (body(style)) {
                text.append(piece);
            }
            return Optional.empty();
        }, Style.EMPTY);
        return text.toString();
    }

    private static Style styleAt(Component out, String needle) {
        if (out == null) {
            return null;
        }
        Style[] found = {null};
        Game.get().visit(out, (style, piece) -> {
            if (found[0] == null && piece.contains(needle)) {
                found[0] = style;
            }
            return Optional.empty();
        }, Style.EMPTY);
        if (found[0] != null) {
            return found[0];
        }
        List<Style> styles = new ArrayList<>();
        StringBuilder all = new StringBuilder();
        List<Integer> owner = new ArrayList<>();
        Game.get().visit(out, (style, piece) -> {
            styles.add(style);
            for (int k = 0; k < piece.length(); k++) {
                owner.add(styles.size() - 1);
            }
            all.append(piece);
            return Optional.empty();
        }, Style.EMPTY);
        int at = all.indexOf(needle);
        return at < 0 ? null : styles.get(owner.get(at));
    }

    private static String family(Style style) {
        String path = path(style);
        String head = "hud/dialogue/text/";
        if (!path.startsWith(head)) {
            return "";
        }
        int slash = path.indexOf('/', head.length());
        return slash < 0 ? "" : path.substring(head.length(), slash);
    }

    private static String path(Style style) {
        return style != null && style.getFont() instanceof FontDescription.Resource r
                ? r.id().getPath() : "";
    }

    private static String offset(int px) {
        return new String(Character.toChars(0xD0000 + px));
    }

    private static Style font(String path) {
        return Style.EMPTY.withFont(new FontDescription.Resource(
                Identifier.withDefaultNamespace(path)));
    }

    private static String json(String text) {
        return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static TranslationStore store(String entries) throws Exception {
        Path dir = Files.createTempDirectory("wynnchayuan-style-store");
        Files.writeString(dir.resolve("quest.json"), "{\n " + entries + "\n}\n",
                StandardCharsets.UTF_8);
        TranslationStore store = new TranslationStore();
        store.loadAll(dir);
        return store;
    }

    private static void setConfig(ModConfig config) throws Exception {
        var field = WynnChaYuan.class.getDeclaredField("config");
        field.setAccessible(true);
        field.set(null, config);
    }

    private static int advance(Component text) {
        int[] total = {0};
        Game.get().visit(text, (style, piece) -> {
            boolean gavellian = family(style).equals("high_gavellian");
            piece.codePoints().forEach(cp -> {
                if (cp >= 0xCF000 && cp <= 0xD1000) {
                    total[0] += cp - 0xD0000;
                    return;
                }
                total[0] += (cp >= 0x1100 && cp <= 0xFFDC ? 10 : gavellian ? 7 : 6)
                        + (style.isBold() ? 1 : 0);
            });
            return Optional.empty();
        }, Style.EMPTY);
        return total[0];
    }

    private static int realWidth(String text) {
        int w = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            w += c >= 0x1100 && c <= 0xFFDC ? 10 : 6;
        }
        return w;
    }
}
