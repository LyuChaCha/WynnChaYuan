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
import java.util.List;
import java.util.Map;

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

    record Hidden(String aspect, String word, String gear) {}

    public static void main(String[] args) throws Exception {
        for (String lang : List.of("zh_tw", "ja_jp")) {
            TranslationStore store = new TranslationStore();
            store.loadAll(Path.of(ROOT, lang));
            for (ModConfig.ItemNames mode : List.of(ModConfig.ItemNames.ON, ModConfig.ItemNames.BOTH)) {
                store.setNameMode(mode);
                run(store, lang + " " + mode);
            }
        }
        System.out.println(failures == 0
                ? "長名稱裡的裝備名：全部通過" : "長名稱裡的裝備名：" + failures + " 項失敗");
        if (failures > 0) {
            System.exit(1);
        }
    }

    private static void run(TranslationStore store, String label) throws Exception {
        List<Hidden> hidden = pick(store, label.substring(0, 5));
        check(label + "：挑得到夾著裝備名的 aspect（" + hidden.size() + "）", hidden.size() >= 10);

        int sameRow = 0, wrapped = 0, alone = 0, list = 0;
        StringBuilder wrong = new StringBuilder();
        for (Hidden h : hidden) {
            String row = shown(store, sameRow(h.aspect()));
            if (row != null && row.contains(h.gear())) {
                sameRow++;
                wrong.append("\n    ").append(row);
            }
            String soft = shown(store, wrappedAfter(h.aspect(), h.word()));
            if (soft != null && soft.contains(h.gear())) {
                wrapped++;
                wrong.append("\n    ").append(soft);
            }
            String own = shown(store, lone(h.word()));
            if (own != null && own.contains(h.gear())) {
                alone++;
            }
            String rows = shown(store, listed(h.word()));
            if (rows != null && rows.contains(h.gear())) {
                list++;
            }
        }
        int n = hidden.size();
        check(label + "：★ 同一列逐字送來的 aspect 名不切出裝備名（" + sameRow + " 條中）" + wrong, sameRow == 0);
        check(label + "：★ 折到下一列的 aspect 名也不切（" + wrapped + " 條中）", wrapped == 0);
        check(label + "：前後顏色不同、自己一格的裝備名照舊翻（" + alone + "/" + n + "）", alone == n);
        check(label + "：上一列沒有留空白就是清單，照舊翻（" + list + "/" + n + "）", list == n);
        check(label + "：旗標用完有放下", !TranslationStore.itemNamesBarred());
    }

    private static List<Hidden> pick(TranslationStore store, String lang) throws Exception {
        JsonObject root = JsonParser.parseString(Files.readString(
                Path.of(ROOT, lang, "aspect.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        List<Hidden> out = new ArrayList<>();
        for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("entries").entrySet()) {
            String src = e.getValue().getAsJsonObject().get("src").getAsString().strip();
            String[] words = src.split(" ");
            for (int i = 1; i < words.length; i++) {
                String word = words[i];
                String gear = store.itemNameOnly(word) ? store.lookup(word) : null;
                if (gear != null && !gear.isBlank() && !gear.equals(word)
                        && !src.contains("{")) {
                    out.add(new Hidden(src, word, gear.replaceAll(" \\(.*\\)$", "")));
                    break;
                }
            }
        }
        return out;
    }

    private static String shown(TranslationStore store, StyledText line) {
        Component out = LineTranslator.translate(line, store);
        return out == null ? null : out.getString();
    }

    private static StyledText sameRow(String aspect) {
        MutableComponent all = Component.empty();
        all.append(icon(HEAD));
        all.append(lit("Zero streak noticed! Spotted ", PINK));
        for (String word : aspect.split("(?<= )")) {
            all.append(lit(word, PURPLE));
        }
        all.append(lit(" after ", PINK));
        all.append(lit("3 tries", GOLD));
        return StyledText.fromComponent(all);
    }

    private static StyledText wrappedAfter(String aspect, String word) {
        int at = aspect.indexOf(" " + word) + 1;
        MutableComponent all = Component.empty();
        all.append(icon(HEAD));
        all.append(lit("Zero streak noticed! Spotted ", PINK));
        all.append(lit(aspect.substring(0, at), PURPLE));
        all.append(lit("\n", PINK));
        all.append(icon(NEXT));
        for (String piece : aspect.substring(at).split("(?<= )")) {
            all.append(lit(piece, PURPLE));
        }
        all.append(lit(" after ", PINK));
        all.append(lit("3 tries", GOLD));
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
