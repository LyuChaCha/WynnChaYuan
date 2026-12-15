package com.wynnchayuan.render;

import com.wynnchayuan.ModConfig;
import com.wynnchayuan.WynnChaYuan;
import com.wynnchayuan.capture.CaptureStore;
import com.wynnchayuan.capture.CombatText;
import com.wynnchayuan.capture.GlyphSplitter;
import com.wynnchayuan.capture.PlayerDataFilter;
import com.wynnchayuan.translate.ErrorDebug;
import com.wynnchayuan.translate.LabelStacks;
import com.wynnchayuan.translate.TranslationStore;
import com.wynntils.core.text.StyledText;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public final class StackedLabels {

    private static final double RANGE = 64.0;

    private static final int CAPTURE_AFTER_TICKS = 20;

    private static final int NEW_STACKS_PER_TICK = 8;

    private record Line(String plain, Component shown, LabelStacks.Window window) {}

    private static volatile Map<Entity, Line> lines = Map.of();

    private static final Map<Display.TextDisplay, Component> APPLIED = new WeakHashMap<>();

    private static final Map<String, List<LabelStacks.Window>> WINDOWS = WynntilsText.lru(256);

    private static final Map<String, Integer> SIGHTED = WynntilsText.lru(512);

    private static long age = -1;

    private StackedLabels() {}

    public static void tick(Minecraft mc) {
        try {
            scan(mc, WynnChaYuan.config(), WynnChaYuan.translations());
        } catch (Throwable t) {
            ErrorDebug.note("StackedLabels#tick", null, t);
            lines = Map.of();
        }
    }

    public static Component lineFor(Entity entity, Component name) {
        Line line = entity == null || name == null ? null : lines.get(entity);
        return line != null && line.plain().equals(name.getString()) ? line.shown() : null;
    }

    public static Component blockFor(Entity entity) {
        Line line = entity == null ? null : lines.get(entity);
        return line == null ? null : line.window().block();
    }

    public static boolean sameStack(Entity a, Entity b) {
        Line one = a == null ? null : lines.get(a);
        Line two = b == null ? null : lines.get(b);
        return one != null && two != null && one.window() == two.window();
    }

    public static void displayChanged(Display.TextDisplay display, Component shown) {
        if (shown == null) {
            APPLIED.remove(display);
        } else {
            APPLIED.put(display, shown);
        }
    }

    public static void clear() {
        lines = Map.of();
        APPLIED.clear();
        WINDOWS.clear();
        SIGHTED.clear();
    }

    private static void scan(Minecraft mc, ModConfig config, TranslationStore store) {
        if (config == null || store == null || mc == null || mc.level == null || mc.player == null
                || config.nametagMode() == ModConfig.NametagMode.OFF) {
            lines = Map.of();
            APPLIED.clear();
            return;
        }
        if (age != store.cacheAge()) {
            WINDOWS.clear();
            SIGHTED.clear();
            APPLIED.clear();
            age = store.cacheAge();
        }
        Map<Entity, Line> next = new IdentityHashMap<>();
        int budget = NEW_STACKS_PER_TICK;
        for (List<LabelStacks.Piece<Entity>> column : columns(mc)) {
            if (column.size() < 2) {
                continue;
            }
            List<StyledText> rows = column.stream().map(LabelStacks.Piece::text).toList();
            String key = key(rows);
            List<LabelStacks.Window> windows = WINDOWS.get(key);
            if (windows == null) {
                if (budget-- <= 0) {
                    continue;
                }
                windows = LabelStacks.translate(rows, store);
                WINDOWS.put(key, windows);
            }
            for (LabelStacks.Window window : windows) {
                for (int i = window.from(); i < window.to(); i++) {
                    LabelStacks.Piece<Entity> piece = column.get(i);
                    next.put(piece.owner(), new Line(piece.text().getComponent().getString(),
                            window.rows().get(i - window.from()), window));
                }
            }
            if (windows.isEmpty() && config.collect()) {
                collect(key, rows);
            }
        }
        lines = next.isEmpty() ? Map.of() : next;
        applyToDisplays(next, config, store);
    }

    private static List<List<LabelStacks.Piece<Entity>>> columns(Minecraft mc) {
        List<LabelStacks.Piece<Entity>> stands = new ArrayList<>();
        List<LabelStacks.Piece<Entity>> displays = new ArrayList<>();
        LookAtTranslator.forEachLabel((entity, text) -> {
            List<LabelStacks.Piece<Entity>> into = entity instanceof ArmorStand ? stands
                    : entity instanceof Display.TextDisplay ? displays : null;
            if (into == null || text == null || !entity.isAlive() || entity.isPassenger()
                    || entity.distanceToSqr(mc.player) > RANGE * RANGE) {
                return;
            }
            String plain = text.getStringWithoutFormatting();
            if (!GlyphSplitter.hasLetter(plain) || CombatText.isIndicator(plain)) {
                return;
            }
            into.add(new LabelStacks.Piece<>(entity, entity.getX(), entity.getY(), entity.getZ(), text));
        });
        List<List<LabelStacks.Piece<Entity>>> columns = new ArrayList<>();
        if (stands.size() >= 2) {
            columns.addAll(LabelStacks.columns(stands));
        }
        if (displays.size() >= 2) {
            columns.addAll(LabelStacks.columns(displays));
        }
        return columns;
    }

    private static String key(List<StyledText> rows) {
        StringBuilder key = new StringBuilder();
        for (StyledText row : rows) {
            key.append(row.getString()).append('\u0001');
        }
        return key.toString();
    }

    private static void applyToDisplays(Map<Entity, Line> next, ModConfig config, TranslationStore store) {
        if (!TextDisplayLabels.replaces(config)) {
            APPLIED.clear();
            return;
        }
        for (Map.Entry<Entity, Line> entry : next.entrySet()) {
            if (entry.getKey() instanceof Display.TextDisplay display
                    && APPLIED.get(display) != entry.getValue().shown()) {
                display.setText(entry.getValue().shown());
                APPLIED.put(display, entry.getValue().shown());
            }
        }
        Iterator<Map.Entry<Display.TextDisplay, Component>> applied = APPLIED.entrySet().iterator();
        while (applied.hasNext()) {
            Display.TextDisplay display = applied.next().getKey();
            if (display != null && !next.containsKey(display)) {
                applied.remove();
                if (!display.isRemoved()) {
                    TextDisplayLabels.restore(display, config, store);
                }
            }
        }
    }

    private static void collect(String key, List<StyledText> rows) {
        if (SIGHTED.merge(key, 1, Integer::sum) != CAPTURE_AFTER_TICKS) {
            return;
        }
        CaptureStore captured = WynnChaYuan.store();
        if (captured == null) {
            return;
        }
        List<String> templates = rows.stream().map(GlyphSplitter::toTemplate).toList();
        if (templates.stream().anyMatch(t -> PlayerDataFilter.carriesPlayerData(t)
                || PlayerDataFilter.looksPlayerNamed(t))
                || templates.stream().allMatch(captured::isTranslated)) {
            return;
        }
        String template = LabelStacks.template(rows);
        if (!PlayerDataFilter.carriesPlayerData(template)
                && !PlayerDataFilter.mentionsOnlinePlayerLoose(template)) {
            captured.record(template, "name", "label", "label/floating/stack");
        }
    }
}
