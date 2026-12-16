package com.wynnchayuan.translate;

import com.wynnchayuan.ModConfig;
import com.wynnchayuan.game.Game;
import com.wynnchayuan.render.TooltipPanel;
import com.wynntils.core.text.StyledText;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.wynnchayuan.Check.check;
import static com.wynnchayuan.Check.failures;

public final class KeepStatsTest {

    private static final Style WYNN = Style.EMPTY.withColor(TextColor.fromRgb(0xFFFFFF))
            .withFont(new FontDescription.Resource(
                    Identifier.withDefaultNamespace("language/wynncraft")));
    private static final Style VALUE = WYNN.withColor(TextColor.fromRgb(0xACFAC6));
    private static final Style PCT = WYNN.withColor(TextColor.fromRgb(0x55FF71));
    private static final Style GREY = Style.EMPTY.withColor(TextColor.fromRgb(0xAAAAAA));
    private static final Style WHITE = Style.EMPTY.withColor(TextColor.fromRgb(0xFFFFFF));
    private static final Style PINK = Style.EMPTY.withColor(TextColor.fromRgb(0xFF55FF));
    private static final Style DARK = Style.EMPTY.withColor(TextColor.fromRgb(0x555555));

    private static final int COLUMN = 130;

    private static final String[][] ID_ROWS = {
        {"Mana Regen ",   "+15/5s", " [91.6%]"},
        {"Walk Speed ",   "+19%",   " [77.7%]"},
        {"Spell Damage ", "+17%",   " [80.0%]"},
        {"Health Regen ", "-15%",   " [20.0%]"},
    };

    private static final String[] MAJOR_ID = {
        "✦ Altruism: ", "Whenever you gain",
        null, "health from your Life Steal",
        null, "and Health Regen IDs, allies",
        null, "within 16 blocks will receive",
        null, "the same amount.",
    };

    public static void main(String[] args) throws Exception {
        TranslationStore store = new TranslationStore();
        store.loadAll(Path.of("src/main/resources/assets/wynnchayuan/translations",
                Languages.DEFAULT));
        store.setNameMode(ModConfig.ItemNames.OFF);
        LineTranslator.measureForTest = KeepStatsTest::measure;
        try {
            config();
            classifier(store);
            gearTooltip(store);
            abilityNode(store);
            characterInfo(store);
            wholeCard();
            raidBuff();
            lootrunBoon();
        } finally {
            LineTranslator.measureForTest = null;
            store.setStatsOriginal(false);
        }
        System.out.println(failures == 0 ? "屬性保留原文：全部通過"
                                         : "屬性保留原文：" + failures + " 項失敗");
        System.exit(failures == 0 ? 0 : 1);
    }

    private static void config() throws Exception {
        Path dir = Files.createTempDirectory("wcy-keep-stats");
        check("★ 新安裝預設關著", !new ModConfig(dir.resolve("fresh.json")).statsOriginal());
        Path old = dir.resolve("old.json");
        Files.writeString(old, "{\"tooltipMode\": \"OFF\"}");
        check("舊設定檔沒有這一欄：關著", !new ModConfig(old).statsOriginal());
        Path on = dir.resolve("on.json");
        Files.writeString(on, "{\"statsOriginal\": true}");
        check("設定檔寫 true 讀得回來", new ModConfig(on).statsOriginal());
        check("新的 TranslationStore 預設關著", !new TranslationStore().statsOriginal());
    }

    private static void classifier(TranslationStore store) {
        String[] stats = {
            "Spell Damage +17% [80.0%]",
            "+22 Main Attack Damage [45%]",
            "+12% Spell Damage",
            "Water Spell Damage -5 to -9",
            "Attack Speed +1 tier",
            "Mana Steal +5/3s",
            "+5/3s Mana Steal",
            "Strength +10",
            "Durability 120/200",
            "✔ Combat Lv. Min: 85",
            "Mana Cost: 30",
            "✖ Cooldown: 3 seconds",
            "Total Damage: 120% (of your DPS)",
            "(✣ Damage: 25%)",
            "Unassigned Skill Points: 5",
            "370 DPS",
        };
        for (String row : stats) {
            check("屬性列：「" + row + "」（模板 " + template(row) + "）",
                    StatRows.isStat(styled(row), store));
        }
        StyledText requirement = requirementRow(" Class Type", "Mage/Dark Wizard");
        check("屬性列：需求列（圖示＋標籤＋欄距＋職業，模板 "
                        + com.wynnchayuan.capture.LineParts.of(requirement).template() + "）",
                StatRows.isStat(requirement, store));
        String[] prose = {
            "Grants extra courage to everyone nearby by +5.",
            "Deal Fire Spell Damage of a very strange kind 5",
            "✦ Altruism: Whenever you gain",
            "within 16 blocks will receive",
            "Upgrade your Strength skill",
            "View your current character",
            "Legendary Bow",
            "Required Ability: Arrow Bomb",
            "Left Click to view contents",
        };
        for (String row : prose) {
            check("不是屬性列：「" + row + "」（模板 " + template(row) + "）",
                    !StatRows.isStat(styled(row), store));
        }
    }

    private static void gearTooltip(TranslationStore store) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal("Capricorn"));
        lines.add(Component.literal("Capricorn"));
        lines.add(Component.empty());
        for (String[] r : ID_ROWS) {
            lines.add(valueColumnRow(r[0], r[1], r[2]));
        }
        lines.add(Component.empty());
        for (int i = 0; i < MAJOR_ID.length; i += 2) {
            MutableComponent line = Component.empty();
            if (MAJOR_ID[i] != null) {
                line.append(Component.literal(MAJOR_ID[i]).withStyle(PINK));
            }
            lines.add(line.append(Component.literal(MAJOR_ID[i + 1]).withStyle(GREY)));
        }
        int majorFrom = 4 + ID_ROWS.length;
        lines.add(Component.empty());
        lines.add(Component.literal("Elemental Damage").withStyle(GREY));

        store.setStatsOriginal(false);
        List<Component> baseline = TooltipPanel.translateLines(lines, store);
        store.setStatsOriginal(true);
        store.setStatsOriginal(false);
        List<Component> off = TooltipPanel.translateLines(lines, store);
        check("★ 關著：結果跟原本完全一樣", text(off).equals(text(baseline)));
        check("關著：屬性列照常翻成中文（" + off.get(3).getString() + "）",
                !off.get(3).getString().contains("Mana Regen"));

        store.setStatsOriginal(true);
        List<Component> on = TooltipPanel.translateLines(lines, store);
        dump(lines, on);
        check("開著：行數跟關著時一樣", on.size() == off.size());
        for (int i = 3; i < 3 + ID_ROWS.length; i++) {
            String want = lines.get(i).getString();
            String got = on.get(i).getString();
            check("★ 開著：屬性列留英文（" + got + "）", want.equals(got));
            int wantX = valueX(lines.get(i));
            int gotX = valueX(on.get(i));
            check("開著：「" + ID_ROWS[i - 3][0].strip() + "」數值欄位置不變（原文 " + wantX
                    + "、現在 " + gotX + "）", wantX == gotX);
            check("開著：整列寬度不變", measure(lines.get(i)) == measure(on.get(i)));
        }
        String major = joined(on, majorFrom, majorFrom + MAJOR_ID.length / 2);
        check("★ 開著：Major ID 名稱與說明照樣翻（" + shorten(major) + "）",
                !major.contains("Altruism") && !major.contains("Whenever"));
        String tail = on.get(on.size() - 1).getString();
        check("開著：沒有數值的單獨標籤列照樣翻（" + tail + "）", !tail.contains("Elemental"));
    }

    private static void abilityNode(TranslationStore store) {
        List<Component> t = new ArrayList<>();
        t.add(line("Arrow Bomb", WHITE.withBold(true)));
        t.add(Component.empty());
        t.add(line("Doubles Main Attack arrows", GREY));
        t.add(line("and reduces their damage.", GREY));
        t.add(line("(Harder to hit distant enemies)", GREY));
        t.add(Component.empty());
        t.add(line("✺ ", PINK, "Mana Cost: ", GREY, "50", WHITE));
        t.add(line("⚔ ", PINK, "Total Damage: ", GREY, "160% ", WHITE, "(of your DPS)", DARK));
        t.add(line("   ", GREY, "(", DARK, "✣ ", PINK, "Damage: 60%)", DARK));
        t.add(line("➼ ", PINK, "Range: ", GREY, "26 Blocks", WHITE));
        t.add(Component.empty());
        t.add(line("✔ ", WHITE, "Ability Points: ", GREY, "1", WHITE));

        store.setStatsOriginal(false);
        List<Component> off = TooltipPanel.translateLines(t, store);
        store.setStatsOriginal(true);
        List<Component> on = TooltipPanel.translateLines(t, store);
        dump(t, on);
        check("前提：關著時數值列有翻（" + row(off, 6) + "）", !row(off, 6).contains("Mana Cost"));
        for (int i : new int[] {6, 7, 8, 9, 11}) {
            check("★ 技能樹：數值列留英文（" + row(on, i) + "）",
                    row(on, i).equals(t.get(i).getString()));
        }
        check("★ 技能樹：敘述照樣翻（" + row(on, 2) + "）",
                row(on, 2).equals(row(off, 2)) && !row(on, 2).contains("Doubles"));
    }

    private static void characterInfo(TranslationStore store) {
        List<Component> t = new ArrayList<>();
        t.add(line("Character Info", WHITE));
        t.add(Component.empty());
        t.add(line("Unassigned Skill Points: ", GREY, "5", WHITE));
        t.add(line("Quests: ", GREY, "120/261 ", WHITE, "[45%]", DARK));
        t.add(Component.empty());
        t.add(line("View your current character", GREY));
        t.add(line("information, assign skill points,", GREY));
        t.add(line("access your ability tree, and more", GREY));
        store.setStatsOriginal(true);
        List<Component> on = TooltipPanel.translateLines(t, store);
        dump(t, on);
        check("★ 角色資訊：技能點列留英文（" + row(on, 2) + "）",
                row(on, 2).equals(t.get(2).getString()));
        check("角色資訊：任務數那列留英文（" + row(on, 3) + "）",
                row(on, 3).equals(t.get(3).getString()));
        check("★ 角色資訊：說明照樣翻（" + row(on, 5) + "）", !row(on, 5).contains("View"));
        check("角色資訊：標題照樣翻（" + row(on, 0) + "）", !row(on, 0).contains("Character"));
    }

    private static StyledText requirementRow(String label, String value) {
        Style sprite = Style.EMPTY.withFont(new FontDescription.Resource(
                Identifier.withDefaultNamespace("tooltip/requirement/sprite")));
        int labelWidth = measure(Component.literal(label));
        MutableComponent row = Component.empty()
                .append(Component.literal(new String(Character.toChars(0xE006))
                        + SpaceOffset.encode(-1)).withStyle(sprite))
                .append(Component.literal(label + SpaceOffset.encode(-labelWidth)
                        + SpaceOffset.encode(150)).withStyle(WYNN))
                .append(Component.literal(value).withStyle(WYNN));
        return StyledText.fromComponent(row);
    }

    private static void wholeCard() throws Exception {
        Path extra = Files.createTempDirectory("wcy-keep-stats-card");
        Files.writeString(extra.resolve("misc.json"), """
                {
                  "Zzyzx Blessing\n+{~} Mana Steal\n+{~} Main Attack Damage\nClick to Choose":
                    "測試祝福\n+{~} 魔力竊取\n+{~} 普攻傷害\n點擊選擇",
                  "Zzyzx Ward\n+{~} Mana Steal\n+{~} Main Attack Damage\nClick to Choose":
                    "測試守護：+{~} 魔力竊取\n+{~} 普攻傷害\n點擊選擇"
                }
                """, java.nio.charset.StandardCharsets.UTF_8);
        TranslationStore store = new TranslationStore();
        store.loadAll(List.of(Path.of("src/main/resources/assets/wynnchayuan/translations",
                Languages.DEFAULT), extra));

        List<Component> card = card("Zzyzx Blessing");
        check("前提：卡片裡的數值列本身算屬性列",
                StatRows.isStat(StyledText.fromComponent(card.get(1)), store));
        store.setStatsOriginal(false);
        List<Component> off = TooltipPanel.translateLines(card, store);
        store.setStatsOriginal(true);
        List<Component> on = TooltipPanel.translateLines(card, store);
        dump(card, on);
        check("前提：關著時整段卡片翻得出來（" + row(off, 0) + "）", row(off, 0).contains("測試祝福"));
        check("前提：關著時數值列跟著整段翻（" + row(off, 1) + "）", row(off, 1).contains("魔力竊取"));
        for (int k : new int[] {1, 2}) {
            check("★ 整段卡片：屬性列換回原文（" + row(on, k) + "）",
                    row(on, k).equals(card.get(k).getString()));
            check("整段卡片：換回的列保住原文的顏色",
                    java.util.Objects.equals(colourOf(on.get(k), "+"), colourOf(card.get(k), "+"))
                            && java.util.Objects.equals(colourOf(on.get(k), "M"),
                                    colourOf(card.get(k), "M")));
        }
        for (int k : new int[] {0, 3}) {
            check("★ 整段卡片：其他列還是整段的譯文（" + row(on, k) + "）",
                    on.get(k).equals(off.get(k)));
        }

        List<Component> ward = card("Zzyzx Ward");
        store.setStatsOriginal(false);
        List<Component> wardOff = TooltipPanel.translateLines(ward, store);
        store.setStatsOriginal(true);
        List<Component> wardOn = TooltipPanel.translateLines(ward, store);
        dump(ward, wardOn);
        check("前提：行數不同的整段也翻得出來（" + row(wardOff, 0) + "）",
                row(wardOff, 0).contains("測試守護"));
        check("★ 行數對不上：開著跟關著完全相同，不拆開", wardOn.equals(wardOff));
    }

    private static List<Component> card(String name) {
        List<Component> card = new ArrayList<>();
        card.add(Component.literal(name));
        card.add(line("+4", WHITE, " Mana Steal", GREY));
        card.add(line("+120", WHITE, " Main Attack Damage", GREY));
        card.add(Component.literal("Click to Choose"));
        return card;
    }

    private static void raidBuff() {
        TranslationStore store = new TranslationStore();
        store.loadAll(Path.of("src/main/resources/assets/wynnchayuan/translations", Languages.DEFAULT));
        Style glyphA = Style.EMPTY.withFont(new FontDescription.Resource(
                Identifier.withDefaultNamespace("raid/buff")));
        Style glyphB = glyphA.withColor(TextColor.fromRgb(0xFFAA00));
        Style aqua = Style.EMPTY.withColor(TextColor.fromRgb(0x55FFFF));
        MutableComponent all = Component.empty()
                .append(Component.literal("\uE001").withStyle(glyphA))
                .append(Component.literal("\uE002").withStyle(glyphB))
                .append(Component.literal("\n\n"))
                .append(Component.literal("+450").withStyle(aqua))
                .append(Component.literal(" Health").withStyle(GREY))
                .append(Component.literal("\n"))
                .append(Component.literal("+12/3s").withStyle(aqua))
                .append(Component.literal(" Life Steal").withStyle(GREY))
                .append(Component.literal("\n"))
                .append(Component.literal("+90").withStyle(aqua))
                .append(Component.literal(" Health Regen").withStyle(GREY))
                .append(Component.literal("\n\n"))
                .append(Component.literal(" You chose this Buff!").withStyle(PINK));
        StyledText label = StyledText.fromComponent(all);
        for (int path = 0; path < 2; path++) {
            String name = path == 0 ? "raid 加持卡（就地取代）" : "raid 加持卡（注視小框）";
            store.setStatsOriginal(false);
            Component off = path == 0 ? LineTranslator.translateLabel(label, store)
                                      : LineTranslator.translateFloating(label, store);
            store.setStatsOriginal(true);
            Component on = path == 0 ? LineTranslator.translateLabel(label, store)
                                     : LineTranslator.translateFloating(label, store);
            String offText = off == null ? "" : off.getString();
            String onText = on == null ? "" : on.getString();
            System.out.println("  " + name + " 關：" + offText.replace("\n", "⏎"));
            System.out.println("  " + name + " 開：" + onText.replace("\n", "⏎"));
            check(name + "：前提，關著時整段翻得出來", offText.contains("生命竊取"));
            String[] want = all.getString().split("\n", -1);
            String[] got = onText.split("\n", -1);
            String[] was = offText.split("\n", -1);
            check(name + "：行數不變", got.length == want.length);
            if (got.length != want.length || was.length != want.length) {
                continue;
            }
            for (int k = 2; k <= 4; k++) {
                check("★ " + name + "：屬性列留英文（" + got[k] + "）", got[k].equals(want[k]));
            }
            check("★ " + name + "：結尾那句照樣翻（" + got[6] + "）",
                    got[6].equals(was[6]) && !got[6].contains("chose"));
            check(name + "：圖示列沒動", got[0].equals(was[0]));
            check(name + "：數值是原文的青色",
                    java.util.Objects.equals(colourOf(on, "+450"), 0x55FFFF));
            check(name + "：屬性名是原文的灰色",
                    java.util.Objects.equals(colourOf(on, "Life Steal"), 0xAAAAAA));
            check(name + "：結尾那句的顏色跟關著時一樣（" + colourOf(on, got[6].strip()) + "）",
                    colourOf(on, got[6].strip()) != null
                            && colourOf(on, got[6].strip()).equals(colourOf(off, was[6].strip())));
        }
        store.setStatsOriginal(false);
    }

    private static void lootrunBoon() {
        TranslationStore store = new TranslationStore();
        store.loadAll(Path.of("src/main/resources/assets/wynnchayuan/translations", Languages.DEFAULT));
        Style aqua = Style.EMPTY.withColor(TextColor.fromRgb(0x55FFFF));
        List<Component> tip = new ArrayList<>();
        tip.add(line("Persnickety", GREY));
        tip.add(line(" ", GREY));
        tip.add(line("Once you have been offered a", GREY));
        tip.add(line("Blue or Purple Beacon more", GREY));
        tip.add(line("than ", GREY, "20", aqua, " times this Lootrun,", GREY));
        tip.add(line("gain ", GREY, "+5%", aqua, " Elemental Damage", GREY));
        tip.add(line(" ", GREY));
        tip.add(line("+13%", aqua, " Walk Speed", GREY));
        tip.add(line("+450", aqua, " Health Regen", GREY));
        tip.add(line(" ", GREY));
        tip.add(line("Click to choose!", GREY));
        store.setStatsOriginal(false);
        List<Component> off = TooltipPanel.translateLines(tip, store);
        store.setStatsOriginal(true);
        List<Component> on = TooltipPanel.translateLines(tip, store);
        dump(tip, on);
        check("Lootrun 賜福卡：前提，關著時敘述翻得出來（" + row(off, 2) + "）",
                !row(off, 2).contains("offered"));
        check("Lootrun 賜福卡：行數跟關著時一樣", on.size() == off.size());
        if (on.size() != off.size()) {
            return;
        }
        List<String> changed = new ArrayList<>();
        for (int k = 0; k < on.size(); k++) {
            if (!on.get(k).equals(off.get(k))) {
                changed.add(row(on, k));
            }
        }
        check("★ Lootrun 賜福卡：只有兩列屬性列留英文，其他列（敘述、句中的屬性）跟關著一樣（變動的列："
                        + changed + "）",
                changed.equals(List.of("+13% Walk Speed", "+450 Health Regen")));
        check("Lootrun 賜福卡：敘述是譯文", text(on).stream().anyMatch(t -> t.contains("信標")));
        store.setStatsOriginal(false);
    }

    private static Integer colourOf(Component line, String needle) {
        StringBuilder text = new StringBuilder();
        List<Style> styles = new ArrayList<>();
        Game.get().visit(line, (style, s) -> {
            for (int i = 0; i < s.length(); i++) {
                text.append(s.charAt(i));
                styles.add(style);
            }
            return Optional.empty();
        }, Style.EMPTY);
        int at = needle.isEmpty() ? -1 : text.indexOf(needle);
        if (at < 0 || styles.get(at).getColor() == null) {
            return null;
        }
        return styles.get(at).getColor().getValue();
    }

    private static String row(List<Component> out, int i) {
        return i < out.size() ? out.get(i).getString() : "";
    }

    private static StyledText styled(String text) {
        return StyledText.fromComponent(Component.literal(text));
    }

    private static String template(String text) {
        return com.wynnchayuan.capture.LineParts.of(styled(text)).template();
    }

    private static List<String> text(List<Component> lines) {
        return lines.stream().map(Component::getString).toList();
    }

    private static String joined(List<Component> lines, int from, int to) {
        StringBuilder out = new StringBuilder();
        for (int i = from; i < to && i < lines.size(); i++) {
            out.append(lines.get(i).getString()).append(' ');
        }
        return out.toString();
    }

    private static String shorten(String text) {
        return text.length() > 40 ? text.substring(0, 40) + "…" : text;
    }

    private static void dump(List<Component> before, List<Component> after) {
        for (int i = 0; i < Math.max(before.size(), after.size()); i++) {
            System.out.println("  " + row(before, i) + "  →  " + row(after, i));
        }
    }

    private static MutableComponent line(Object... parts) {
        MutableComponent m = Component.empty();
        for (int i = 0; i < parts.length; i += 2) {
            m.append(Component.literal((String) parts[i]).withStyle((Style) parts[i + 1]));
        }
        return m;
    }

    private static Component valueColumnRow(String label, String value, String pct) {
        MutableComponent c = Component.empty();
        c.append(Component.literal(label).withStyle(WYNN));
        c.append(Component.literal(SpaceOffset.encode(COLUMN - measure(Component.literal(label + value))))
                .withStyle(SpaceOffset.styleFor(WYNN)));
        c.append(Component.literal(value).withStyle(VALUE));
        c.append(Component.literal(pct).withStyle(PCT));
        return c;
    }

    private static int valueX(Component c) {
        int[] x = {0};
        int[] found = {Integer.MIN_VALUE};
        Game.get().visit(c, (style, text) -> {
            text.codePoints().forEach(cp -> {
                if (found[0] != Integer.MIN_VALUE) {
                    return;
                }
                if (cp == '+' || cp == '-') {
                    found[0] = x[0];
                    return;
                }
                x[0] += advance(cp);
            });
            return Optional.empty();
        }, Style.EMPTY);
        return found[0];
    }

    private static int advance(int cp) {
        if (cp >= 0xCF000 && cp <= 0xD0400) {
            return cp - 0xD0000;
        }
        if (cp >= 0x2E80) {
            return 9;
        }
        return switch (cp) {
            case 'i', '.', ':', ',', ';', '!' -> 2;
            case 'l' -> 3;
            case '[', ']', '(', ')' -> 4;
            case 't', 'I', ' ' -> 4;
            case 'f', 'k' -> 5;
            default -> 6;
        };
    }

    static int measure(Component component) {
        int[] w = {0};
        Game.get().visit(component, (style, text) -> {
            text.codePoints().forEach(cp -> w[0] += advance(cp));
            return Optional.empty();
        }, Style.EMPTY);
        return w[0];
    }
}
