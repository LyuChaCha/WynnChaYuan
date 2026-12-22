package com.wynnchayuan.client;

import com.wynnchayuan.WynnChaYuan;
import com.wynnchayuan.client.ui.Row;
import com.wynnchayuan.client.ui.Ui;
import com.wynnchayuan.font.BundledFont;
import com.wynnchayuan.font.FontCatalog;
import com.wynnchayuan.font.FontFit;
import com.wynnchayuan.font.FontSwap;
import com.wynnchayuan.font.FontTuning;
import com.wynnchayuan.game.Game;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

final class FontTab {

    static final int SIZE_LO = (int) (FontFit.MIN_SIZE * 2);
    static final int SIZE_HI = (int) (FontFit.MAX_SIZE * 2);
    static final int OFFSET_SPAN = (int) (FontFit.MAX_OFFSET * 2);

    static boolean tuningLatin;

    List<Row> fonts() {
        List<Row> rows = new ArrayList<>();
        rows.add(Row.select("font.choice", SettingsScreen.t("font.choice"), SettingsScreen.t("font.choice.hint"))
                .choices(FontTab::choices)
                .current(() -> SettingsScreen.cfg().textFont())
                .choose(id -> SettingsScreen.cfg().setTextFont(id))
                .reset(() -> FontCatalog.DEFAULT.equals(SettingsScreen.cfg().textFont()),
                        () -> SettingsScreen.cfg().setTextFont(FontCatalog.DEFAULT)));
        rows.add(Row.select("font.latin", SettingsScreen.t("font.latin"), SettingsScreen.t("font.latin.hint"))
                .choices(FontTab::latinChoices)
                .current(() -> SettingsScreen.cfg().latinFont())
                .choose(id -> SettingsScreen.cfg().setLatinFont(id))
                .reset(() -> FontCatalog.FOLLOW.equals(SettingsScreen.cfg().latinFont()),
                        () -> SettingsScreen.cfg().setLatinFont(FontCatalog.FOLLOW)));
        rows.add(Row.segment("font.target", SettingsScreen.t("font.target"), SettingsScreen.t("font.target.hint"))
                .option(T.s("font.target.cjk"), Row.Tone.PLAIN)
                .option(T.s("font.target.latin"), Row.Tone.PLAIN)
                .selected(() -> tuningLatin ? 1 : 0)
                .pick(i -> tuningLatin = i == 1));
        rows.add(size());
        rows.add(offset());
        rows.add(SettingsScreen.toggle("font.paired", true, SettingsScreen.cfg()::textFontPaired,
                SettingsScreen.cfg()::toggleTextFontPaired));
        rows.add(Row.status("font.status", SettingsScreen.t("font.status"), FontTab::statusHint)
                .label(FontTab::statusLabel)
                .labelColour(FontTab::statusColour)
                .run(FontSwap::reloadFile));
        rows.add(Row.action("font.folder", SettingsScreen.t("font.folder"), SettingsScreen.t("font.folder.hint"))
                .label(SettingsScreen.t("font.folder.button"))
                .run(FontTab::openFolder));
        return rows;
    }

    private static List<Row.Choice> choices() {
        return FontCatalog.list(WynnChaYuan.configDir()).stream().map(FontTab::choice).toList();
    }

    private static List<Row.Choice> latinChoices() {
        return FontCatalog.latinList(WynnChaYuan.configDir()).stream().map(FontTab::choice).toList();
    }

    private static Row.Choice choice(FontCatalog.Entry e) {
        return switch (e.kind()) {
            case MINECRAFT -> new Row.Choice(e.id(), T.s("font.choice.minecraft"), "MC", false);
            case BUNDLED -> new Row.Choice(e.id(), T.s("font.choice.bundled"),
                    BundledFont.region(WynnChaYuan.language()).name(), true);
            case FOLLOW -> new Row.Choice(e.id(), T.s("font.latin.follow"), "Aa", true);
            case FILE -> new Row.Choice(e.id(), e.name(), e.usable() ? e.format() : "!", false);
        };
    }

    private static String tuningKey() {
        if (!tuningLatin) {
            return SettingsScreen.cfg().textFont();
        }
        String latin = SettingsScreen.cfg().latinFont();
        return FontCatalog.isFile(latin) ? FontCatalog.latinKey(latin) : null;
    }

    private static FontTuning tuning() {
        return SettingsScreen.cfg().fontTuning(tuningKey());
    }

    private static double autoSize() {
        return (tuningLatin ? FontSwap.latinStatus() : FontSwap.status()).autoSize();
    }

    private static String unadjustable() {
        if (tuningKey() != null) {
            return null;
        }
        return FontCatalog.MINECRAFT.equals(SettingsScreen.cfg().latinFont())
                ? T.s("font.latin.fixed") : T.s("font.latin.linked");
    }

    private static void tune(FontTuning next) {
        String key = tuningKey();
        if (key != null) {
            SettingsScreen.cfg().setFontTuningLive(key, next);
        }
    }

    private static Row size() {
        return Row.slider("font.size", SettingsScreen.t("font.size"), SettingsScreen.t("font.size.hint"))
                .range(SIZE_LO, SIZE_HI)
                .value(() -> (int) Math.round(tuning().sizeOr(autoSize()) * 2))
                .slide(v -> tune(tuning().withSize(v / 2.0)))
                .format(v -> {
                    String fixed = unadjustable();
                    if (fixed != null) {
                        return fixed;
                    }
                    return T.s(tuning().autoSize() ? "font.size.auto" : "font.px", number(v / 2.0));
                })
                .commit(SettingsScreen.cfg()::saveIfDirty)
                .reset(() -> tuning().autoSize(), () -> {
                    tune(tuning().withSize(0));
                    SettingsScreen.cfg().saveIfDirty();
                });
    }

    private static Row offset() {
        return Row.slider("font.offset", SettingsScreen.t("font.offset"), SettingsScreen.t("font.offset.hint"))
                .range(-OFFSET_SPAN, OFFSET_SPAN)
                .value(() -> (int) Math.round(tuning().offset() * 2))
                .slide(v -> tune(tuning().withOffset(v / 2.0)))
                .format(v -> {
                    String fixed = unadjustable();
                    if (fixed != null) {
                        return fixed;
                    }
                    return v == 0 ? T.s("font.offset.auto") : T.s("font.px", (v > 0 ? "+" : "") + number(v / 2.0));
                })
                .commit(SettingsScreen.cfg()::saveIfDirty)
                .reset(() -> tuning().offset() == 0, () -> {
                    tune(tuning().withOffset(0));
                    SettingsScreen.cfg().saveIfDirty();
                });
    }

    static String number(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.1f", v);
    }

    private static String statusLabel() {
        return cjkLabel() + " · " + latinLabel();
    }

    private static String cjkLabel() {
        FontSwap.Status s = FontSwap.status();
        if (FontCatalog.SOURCE_HAN.equals(SettingsScreen.cfg().textFont()) && downloading()) {
            return T.s("font.status.downloading");
        }
        return switch (s.state()) {
            case OFF -> T.s("font.status.off");
            case FAILED -> T.s("font.problem." + s.problem());
            case READY -> "nocjk".equals(s.problem()) ? T.s("font.status.nocjk")
                    : s.regionFallback() ? T.s("font.status.fallback", s.glyphs())
                    : T.s("font.status.ready", s.glyphs());
        };
    }

    private static String latinLabel() {
        FontSwap.Status s = FontSwap.latinStatus();
        return switch (s.state()) {
            case OFF -> T.s("font.status.latin.off");
            case FAILED -> T.s("font.status.latin.failed", T.s("font.problem." + s.problem()));
            case READY -> "nolatin".equals(s.problem()) ? T.s("font.status.latin.none")
                    : T.s("font.status.latin.ready", s.glyphs());
        };
    }

    private static int statusColour() {
        FontSwap.Status cjk = FontSwap.status();
        FontSwap.Status latin = FontSwap.latinStatus();
        int a = severity(cjk);
        int b = severity(latin);
        if (a != b) {
            return colourOf(a > b ? cjk : latin);
        }
        return colourOf(cjk.state() == FontSwap.State.OFF ? latin : cjk);
    }

    private static int severity(FontSwap.Status s) {
        return switch (s.state()) {
            case FAILED -> 2;
            case READY -> s.regionFallback() || !s.problem().isEmpty() ? 1 : 0;
            case OFF -> 0;
        };
    }

    private static int colourOf(FontSwap.Status s) {
        return switch (s.state()) {
            case OFF -> Ui.TEXT_2;
            case FAILED -> Ui.RED;
            case READY -> s.regionFallback() || !s.problem().isEmpty() ? Ui.AMBER : Ui.GREEN;
        };
    }

    private static String statusHint() {
        String base = T.s("font.status.hint");
        String cjk = FontSwap.status().detail();
        String latin = FontSwap.latinStatus().detail();
        String names = String.join(" / ", Stream.of(cjk, latin).filter(n -> !n.isEmpty()).distinct().toList());
        return names.isEmpty() ? base : base + " (" + names + ")";
    }

    private static boolean downloading() {
        BundledFont.Region want = BundledFont.region(WynnChaYuan.language());
        return BundledFont.phase(want, WynnChaYuan.configDir()) == BundledFont.Phase.DOWNLOADING;
    }

    private static void openFolder() {
        Path dir = WynnChaYuan.configDir();
        if (dir == null) {
            return;
        }
        FontCatalog.prepare(dir);
        FontCatalog.forget();
        Game.get().openPath(FontCatalog.folder(dir));
    }
}
