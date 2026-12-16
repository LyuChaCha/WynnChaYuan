package com.wynnchayuan.translate;

import com.wynnchayuan.game.Game;
import com.wynntils.core.text.StyledText;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static com.wynnchayuan.Check.check;
import static com.wynnchayuan.Check.failures;

public final class StackedLabelTest {

    private static final Path CORPUS = Path.of("src/main/resources/assets/wynnchayuan/translations", "zh_tw");

    private static final String WATER = "Right-Click\nto let the water in.";

    public static void main(String[] args) throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        TranslationStore store = new TranslationStore();
        store.loadAll(CORPUS);

        String whole = TemplateLookup.lookup(WATER, store);
        check("語料有整塊的鍵（" + WATER.replace("\n", "⏎") + "）", whole != null && !whole.isBlank());
        String[] expected = whole == null ? new String[0] : whole.split("\n", -1);

        StyledText top = row("Right-Click", ChatFormatting.DARK_GREEN);
        StyledText bottom = row("to let the water in.", ChatFormatting.GREEN);
        reproduce(store, top, bottom, expected);
        columns(top, bottom);
        translated(store, top, bottom, expected);
        withNameAbove(store, top, bottom);
        rowMismatch();

        System.out.println(failures == 0 ? "\n疊在一起的漂浮字：全部通過"
                : "\n疊在一起的漂浮字：" + failures + " 項失敗");
        System.exit(failures == 0 ? 0 : 1);
    }

    private static void reproduce(TranslationStore store, StyledText top, StyledText bottom,
                                  String[] expected) {
        Component floating = LineTranslator.translateFloating(bottom, store);
        Component label = LineTranslator.translateLabel(bottom, store);
        boolean alone = expected.length == 2
                && (floating != null && floating.getString().contains(expected[1])
                    || label != null && label.getString().contains(expected[1]));
        check("一個實體一行時查不到（重現 #1927）", !alone);
    }

    private static void columns(StyledText top, StyledText bottom) {
        List<LabelStacks.Piece<String>> pieces = List.of(
                new LabelStacks.Piece<>("bottom", 10.501, 65.30, 20.5, bottom),
                new LabelStacks.Piece<>("top", 10.499, 65.55, 20.5, top),
                new LabelStacks.Piece<>("npc", 12.0, 65.55, 20.5, row("Grook", ChatFormatting.GOLD)),
                new LabelStacks.Piece<>("sign", 10.5, 64.20, 20.5, row("Some Sign", ChatFormatting.WHITE)),
                new LabelStacks.Piece<>("drift", 10.5, 64.88, 20.5, row("Drifted", ChatFormatting.WHITE)));
        List<List<String>> got = LabelStacks.columns(pieces).stream()
                .map(c -> c.stream().map(LabelStacks.Piece::owner).toList())
                .toList();
        check("上下疊的兩行併成一欄，由上而下（實際 " + got + "）", got.contains(List.of("top", "bottom")));
        check("旁邊 1.5 格的名牌不併進來", got.contains(List.of("npc")));
        check("同一直線但隔太遠的不併進來", got.contains(List.of("sign")));
        check("行距忽然變大的那一行不併進來", got.contains(List.of("drift")));

        List<LabelStacks.Piece<String>> evenly = List.of(
                new LabelStacks.Piece<>("a", 0, 70.75, 0, row("A line", ChatFormatting.WHITE)),
                new LabelStacks.Piece<>("b", 0, 70.50, 0, row("B line", ChatFormatting.WHITE)),
                new LabelStacks.Piece<>("c", 0, 70.25, 0, row("C line", ChatFormatting.WHITE)),
                new LabelStacks.Piece<>("d", 1, 70.50, 0, row("D line", ChatFormatting.WHITE)));
        List<List<String>> three = LabelStacks.columns(evenly).stream()
                .map(c -> c.stream().map(LabelStacks.Piece::owner).toList())
                .toList();
        check("行距固定的三行併成一欄（實際 " + three + "）", three.contains(List.of("a", "b", "c")));
    }

    private static void translated(TranslationStore store, StyledText top, StyledText bottom,
                                   String[] expected) {
        List<LabelStacks.Window> windows = LabelStacks.translate(List.of(top, bottom), store);
        check("整塊查得到（實際 " + windows.size() + " 段）", windows.size() == 1);
        if (windows.size() != 1 || expected.length != 2) {
            return;
        }
        LabelStacks.Window hit = windows.get(0);
        check("兩個實體都有份", hit.from() == 0 && hit.to() == 2 && hit.rows().size() == 2);
        check("第一個實體拿第一行（實際 " + hit.rows().get(0).getString() + "）",
              hit.rows().get(0).getString().equals(expected[0]));
        check("第二個實體拿第二行（實際 " + hit.rows().get(1).getString() + "）",
              hit.rows().get(1).getString().equals(expected[1]));
        check("第一行保留原本的深綠",
              java.util.Objects.equals(colour(hit.rows().get(0)), TextColor.fromLegacyFormat(ChatFormatting.DARK_GREEN)));
        check("第二行保留原本的綠",
              java.util.Objects.equals(colour(hit.rows().get(1)), TextColor.fromLegacyFormat(ChatFormatting.GREEN)));
        check("整塊的譯文給注視小框用", hit.block().getString().equals(whole(expected)));
    }

    private static void withNameAbove(TranslationStore store, StyledText top, StyledText bottom) {
        StyledText name = row("Qzxwv Guard", ChatFormatting.GOLD);
        List<LabelStacks.Window> windows = LabelStacks.translate(List.of(name, top, bottom), store);
        check("上面多一個查不到的名字：只換下面兩行",
              windows.size() == 1 && windows.get(0).from() == 1 && windows.get(0).to() == 3);
    }

    private static void rowMismatch() throws Exception {
        Path dir = Files.createTempDirectory("wcy-stacked-labels");
        Files.writeString(dir.resolve("label.json"), """
                {
                  "Qzx Alpha\\nQzx Beta": "只有一行",
                  "Qzx Alpha\\nQzx Gamma": "甲\\n乙"
                }
                """, StandardCharsets.UTF_8);
        TranslationStore store = new TranslationStore();
        store.loadAll(List.of(CORPUS, dir));
        List<LabelStacks.Window> single = LabelStacks.translate(List.of(
                row("Qzx Alpha", ChatFormatting.WHITE), row("Qzx Beta", ChatFormatting.WHITE)), store);
        check("譯文行數跟實體數對不上就不翻", single.isEmpty());
        List<LabelStacks.Window> two = LabelStacks.translate(List.of(
                row("Qzx Alpha", ChatFormatting.WHITE), row("Qzx Gamma", ChatFormatting.WHITE)), store);
        check("行數對得上就分回去",
              two.size() == 1 && two.get(0).rows().get(1).getString().equals("乙"));
    }

    private static String whole(String[] lines) {
        return String.join("\n", lines);
    }

    private static StyledText row(String text, ChatFormatting colour) {
        return StyledText.fromComponent(Component.literal(text).withStyle(Style.EMPTY.withColor(colour)));
    }

    private static TextColor colour(Component line) {
        return Game.get().visit(line, (style, text) -> text.isBlank() ? Optional.<TextColor>empty()
                : Optional.ofNullable(style.getColor()), Style.EMPTY).orElse(null);
    }
}
