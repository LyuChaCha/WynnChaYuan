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

final class FontTab {

    static final int SIZE_LO = (int) (FontFit.MIN_SIZE * 2);
    static final int SIZE_HI = (int) (FontFit.MAX_SIZE * 2);
    static final int OFFSET_SPAN = (int) (FontFit.MAX_OFFSET * 2);

    List<Row> fonts() {
        List<Row> rows = new ArrayList<>();
        rows.add(Row.select("font.choice", SettingsScreen.t("font.choice"), SettingsScreen.t("font.choice.hint"))
                .choices(FontTab::choices)
                .current(() -> SettingsScreen.cfg().textFont())
                .choose(id -> SettingsScreen.cfg().setTextFont(id))
                .reset(() -> FontCatalog.DEFAULT.equals(SettingsScreen.cfg().textFont()),
                        () -> SettingsScreen.cfg().setTextFont(FontCatalog.DEFAULT)));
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
        List<Row.Choice> out = new ArrayList<>();
        for (FontCatalog.Entry e : FontCatalog.list(WynnChaYuan.configDir())) {
            out.add(switch (e.kind()) {
                case MINECRAFT -> new Row.Choice(e.id(), T.s("font.choice.minecraft"), "MC", false);
                case BUNDLED -> new Row.Choice(e.id(), T.s("font.choice.bundled"),
                        BundledFont.region(WynnChaYuan.language()).name(), true);
                case FILE -> new Row.Choice(e.id(), e.name(), e.usable() ? e.format() : "!", false);
            });
        }
        return out;
    }

    private static String chosen() {
        return SettingsScreen.cfg().textFont();
    }

    private static FontTuning tuning() {
        return SettingsScreen.cfg().fontTuning(chosen());
    }

    private static double autoSize() {
        return FontSwap.status().autoSize();
    }

    private static Row size() {
        return Row.slider("font.size", SettingsScreen.t("font.size"), SettingsScreen.t("font.size.hint"))
                .range(SIZE_LO, SIZE_HI)
                .value(() -> (int) Math.round(tuning().sizeOr(autoSize()) * 2))
                .slide(v -> SettingsScreen.cfg().setFontTuningLive(chosen(), tuning().withSize(v / 2.0)))
                .format(v -> T.s(tuning().autoSize() ? "font.size.auto" : "font.px", number(v / 2.0)))
                .commit(SettingsScreen.cfg()::saveIfDirty)
                .reset(() -> tuning().autoSize(), () -> {
                    SettingsScreen.cfg().setFontTuningLive(chosen(), tuning().withSize(0));
                    SettingsScreen.cfg().saveIfDirty();
                });
    }

    private static Row offset() {
        return Row.slider("font.offset", SettingsScreen.t("font.offset"), SettingsScreen.t("font.offset.hint"))
                .range(-OFFSET_SPAN, OFFSET_SPAN)
                .value(() -> (int) Math.round(tuning().offset() * 2))
                .slide(v -> SettingsScreen.cfg().setFontTuningLive(chosen(), tuning().withOffset(v / 2.0)))
                .format(v -> v == 0 ? T.s("font.offset.auto")
                        : T.s("font.px", (v > 0 ? "+" : "") + number(v / 2.0)))
                .commit(SettingsScreen.cfg()::saveIfDirty)
                .reset(() -> tuning().offset() == 0, () -> {
                    SettingsScreen.cfg().setFontTuningLive(chosen(), tuning().withOffset(0));
                    SettingsScreen.cfg().saveIfDirty();
                });
    }

    static String number(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.1f", v);
    }

    private static String statusLabel() {
        FontSwap.Status s = FontSwap.status();
        if (FontCatalog.SOURCE_HAN.equals(chosen()) && downloading()) {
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

    private static int statusColour() {
        FontSwap.Status s = FontSwap.status();
        return switch (s.state()) {
            case OFF -> Ui.TEXT_2;
            case FAILED -> Ui.RED;
            case READY -> s.regionFallback() || !s.problem().isEmpty() ? Ui.AMBER : Ui.GREEN;
        };
    }

    private static String statusHint() {
        FontSwap.Status s = FontSwap.status();
        String base = T.s("font.status.hint");
        return s.detail().isEmpty() ? base : base + " (" + s.detail() + ")";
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
