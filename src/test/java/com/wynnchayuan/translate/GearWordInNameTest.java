package com.wynnchayuan.translate;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.wynnchayuan.ModConfig;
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
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import static com.wynnchayuan.Check.check;
import static com.wynnchayuan.Check.failures;

public final class GearWordInNameTest {

    private static final String ROOT = "src/main/resources/assets/wynnchayuan/translations";
    private static final int GREEN = 0x00AA00;
    private static final int PINK = 0xFF55FF;
    private static final int PURPLE = 0xAA00AA;
    private static final int GOLD = 0xFFAA00;
    private static final String HEAD = "\uDBBF\uDFFC\uE100\uDBBF\uDFFF\uE002\uDBBF\uDFFE ";
    private static final String NEXT = "\uDBBF\uDFFC\uE001\uDBC0\uDC06 ";

    record Hidden(String name, int at, String word, String shown, boolean gear) {

        String[] words() {
            return name.split(" ");
        }
    }

    public static void main(String[] args) throws Exception {
        for (String lang : List.of("zh_tw", "ja_jp")) {
            TranslationStore store = new TranslationStore();
            store.loadAll(Path.of(ROOT, lang));
            for (ModConfig.ItemNames mode : List.of(ModConfig.ItemNames.ON, ModConfig.ItemNames.BOTH)) {
                store.setNameMode(mode);
                String label = lang + " " + mode;
                List<Hidden> aspects = pick(store, aspectNames(lang));
                List<Hidden> missions = pick(store, new TreeSet<>(LootrunNames.names()));
                long plain = aspects.stream().filter(h -> !h.gear()).count();
                check(label + "：挑得到夾著可翻單字的 aspect（" + aspects.size() + "，其中一般單字 " + plain + "）",
                        aspects.size() >= 30 && plain >= 8);
                check(label + "：挑得到夾著可翻單字的使命名（" + missions.size() + "）", missions.size() >= 6);
                run(store, label + " aspect", aspects);
                run(store, label + " 使命", missions);
                knownMessage(store, label);
            }
        }
        System.out.println(failures == 0
                ? "長名稱裡的單字：全部通過" : "長名稱裡的單字：" + failures + " 項失敗");
        if (failures > 0) {
            System.exit(1);
        }
    }

    private static void run(TranslationStore store, String label, List<Hidden> hidden) {
        int sameRow = 0, wrapped = 0, alone = 0, list = 0;
        StringBuilder wrong = new StringBuilder();
        for (Hidden h : hidden) {
            String row = shown(store, sameRow(h.name()));
            if (row != null && !row.contains(h.name())) {
                sameRow++;
                wrong.append("\n    ").append(row);
            }
            int cut = Math.max(1, h.at());
            String[] words = h.words();
            String head = String.join(" ", Arrays.copyOfRange(words, 0, cut));
            String rest = String.join(" ", Arrays.copyOfRange(words, cut, words.length));
            String soft = shown(store, wrappedAt(head, rest));
            if (soft != null && !(soft.contains(head) && soft.contains(rest))) {
                wrapped++;
                wrong.append("\n    ").append(soft.replace("\n", "⏎"));
            }
            String own = shown(store, lone(h.word()));
            if (own != null && own.contains(h.shown())) {
                alone++;
            }
            String rows = shown(store, listed(h.word()));
            if (rows != null && rows.contains(h.shown())) {
                list++;
            }
        }
        int n = hidden.size();
        check(label + "：★ 同一列逐字送來的名稱一個字都不翻（" + sameRow + "/" + n + " 條被拆）" + wrong, sameRow == 0);
        check(label + "：★ 折到下一列的名稱也不翻（" + wrapped + "/" + n + " 條被拆）", wrapped == 0);
        check(label + "：前後顏色不同、自己一格的單字照舊翻（" + alone + "/" + n + "）", alone == n);
        check(label + "：上一列沒有留空白就是清單，照舊翻（" + list + "/" + n + "）", list == n);
        check(label + "：旗標用完有放下", !TranslationStore.itemNamesBarred());
    }

    private static void knownMessage(TranslationStore store, String label) {
        String head = "Trapper's Embodiment of ";
        String rest = "Persistence Predation ";
        String merged = shown(store, dryStreak(head, List.of(rest)));
        String split = shown(store, dryStreak(head, List.of(rest.split("(?<= )"))));
        check(label + "：語料有整句的空窗訊息逐字送來照樣整句翻", merged != null && merged.equals(split)
                && !merged.contains("Dry streak"));
    }

    private static TreeSet<String> aspectNames(String lang) throws Exception {
        JsonObject root = JsonParser.parseString(Files.readString(
                Path.of(ROOT, lang, "aspect.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        TreeSet<String> out = new TreeSet<>();
        for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("entries").entrySet()) {
            out.add(e.getValue().getAsJsonObject().get("src").getAsString().strip());
        }
        return out;
    }

    private static List<Hidden> pick(TranslationStore store, TreeSet<String> names) {
        List<Hidden> out = new ArrayList<>();
        for (String name : names) {
            String[] words = name.split(" ");
            if (name.contains("{") || words.length < 2) {
                continue;
            }
            for (int i = 0; i < words.length; i++) {
                String word = words[i];
                String dst = word.length() < 3 ? null : store.lookup(word);
                if (dst == null || dst.isBlank() || dst.equals(word)) {
                    continue;
                }
                boolean gear = store.itemNameOnly(word);
                String shown = gear ? dst.replaceAll(" \\(.*\\)$", "") : dst;
                out.add(new Hidden(name, i, word, shown, gear));
                break;
            }
        }
        return out;
    }

    private static String shown(TranslationStore store, StyledText line) {
        Component out = LineTranslator.translate(line, store);
        return out == null ? null : out.getString();
    }

    private static StyledText sameRow(String name) {
        MutableComponent all = Component.empty();
        all.append(icon(HEAD));
        all.append(lit("Zero streak noticed! Spotted ", PINK));
        for (String word : name.split("(?<= )")) {
            all.append(lit(word, PURPLE));
        }
        all.append(lit(" after ", PINK));
        all.append(lit("3 tries", GOLD));
        return StyledText.fromComponent(all);
    }

    private static StyledText wrappedAt(String head, String rest) {
        MutableComponent all = Component.empty();
        all.append(icon(HEAD));
        all.append(lit("Zero streak noticed! Spotted ", PINK));
        all.append(lit(head + " ", PURPLE));
        all.append(lit("\n", PINK));
        all.append(icon(NEXT));
        for (String piece : rest.split("(?<= )")) {
            all.append(lit(piece, PURPLE));
        }
        all.append(lit(" after ", PINK));
        all.append(lit("3 tries", GOLD));
        return StyledText.fromComponent(all);
    }

    private static StyledText dryStreak(String head, List<String> rest) {
        MutableComponent all = Component.empty();
        all.append(icon(HEAD));
        all.append(lit("Dry streak broken! Found ", PINK));
        all.append(lit(head, PURPLE));
        all.append(lit("\n", PINK));
        all.append(icon(NEXT));
        rest.forEach(piece -> all.append(lit(piece, PURPLE)));
        all.append(lit(" after ", PINK));
        all.append(lit("17 raids", GOLD));
        all.append(lit(" and ", PINK));
        all.append(lit("330 aspect pulls", GOLD));
        all.append(lit(" \n", PINK));
        all.append(icon(NEXT));
        all.append(lit("without a mythic. ", PINK));
        return StyledText.fromComponent(all);
    }

    private static StyledText lone(String word) {
        MutableComponent all = Component.empty();
        all.append(icon(HEAD));
        all.append(lit("Zero streak noticed! Spotted ", PINK));
        all.append(lit(word, PURPLE));
        all.append(lit(" after ", PINK));
        all.append(lit("3 tries", GOLD));
        return StyledText.fromComponent(all);
    }

    private static StyledText listed(String word) {
        MutableComponent all = Component.empty();
        all.append(icon(HEAD));
        all.append(lit("Zero streak noticed! Spotted", PURPLE));
        all.append(lit("\n", PINK));
        all.append(icon(NEXT));
        all.append(lit(word, PURPLE));
        all.append(lit(" after ", PINK));
        all.append(lit("3 tries", GOLD));
        return StyledText.fromComponent(all);
    }

    private static MutableComponent lit(String text, int colour) {
        return Component.literal(text).withStyle(Style.EMPTY.withColor(TextColor.fromRgb(colour)));
    }

    private static MutableComponent icon(String glyphs) {
        return Component.literal(glyphs).withStyle(Style.EMPTY
                .withColor(TextColor.fromRgb(GREEN))
                .withFont(new FontDescription.Resource(Identifier.parse("minecraft:chat/prefix"))));
    }
}
