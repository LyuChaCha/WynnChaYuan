package com.wynnchayuan.translate;

import com.wynnchayuan.capture.GlyphSplitter;
import com.wynnchayuan.game.Game;
import com.wynntils.core.text.StyledText;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class LabelStacks {

    static final double SAME_SPOT = 0.05;

    static final double MIN_GAP = 0.15;

    static final double MAX_GAP = 0.45;

    static final double GAP_DRIFT = 0.06;

    private static final double CELL = 0.1;

    private LabelStacks() {}

    public record Piece<T>(T owner, double x, double y, double z, StyledText text) {

        int rows() {
            return rowCount(text);
        }
    }

    public record Window(int from, int to, Component block, List<Component> rows) {}

    public static <T> List<List<Piece<T>>> columns(Collection<Piece<T>> pieces) {
        List<Piece<T>> topDown = new ArrayList<>(pieces);
        topDown.sort(Comparator.comparingDouble((Piece<T> p) -> p.y()).reversed());
        Map<Long, List<List<Piece<T>>>> bottoms = new HashMap<>();
        List<List<Piece<T>>> columns = new ArrayList<>();
        for (Piece<T> piece : topDown) {
            List<Piece<T>> column = columnAbove(piece, bottoms);
            if (column == null) {
                column = new ArrayList<>();
                columns.add(column);
            } else {
                Piece<T> bottom = column.get(column.size() - 1);
                List<Piece<T>> stale = column;
                bottoms.get(cell(bottom.x(), bottom.z())).removeIf(c -> c == stale);
            }
            column.add(piece);
            bottoms.computeIfAbsent(cell(piece.x(), piece.z()), k -> new ArrayList<>()).add(column);
        }
        return columns;
    }

    private static <T> List<Piece<T>> columnAbove(Piece<T> piece, Map<Long, List<List<Piece<T>>>> bottoms) {
        long cx = (long) Math.floor(piece.x() / CELL);
        long cz = (long) Math.floor(piece.z() / CELL);
        List<Piece<T>> best = null;
        double bestGap = Double.MAX_VALUE;
        for (long dx = -1; dx <= 1; dx++) {
            for (long dz = -1; dz <= 1; dz++) {
                for (List<Piece<T>> column : bottoms.getOrDefault(key(cx + dx, cz + dz), List.of())) {
                    double gap = gapBelow(column, piece);
                    if (gap >= 0 && gap < bestGap) {
                        best = column;
                        bestGap = gap;
                    }
                }
            }
        }
        return best;
    }

    private static <T> double gapBelow(List<Piece<T>> column, Piece<T> piece) {
        Piece<T> bottom = column.get(column.size() - 1);
        if (Math.abs(bottom.x() - piece.x()) > SAME_SPOT || Math.abs(bottom.z() - piece.z()) > SAME_SPOT) {
            return -1;
        }
        double gap = bottom.y() - piece.y();
        int rows = Math.max(bottom.rows(), piece.rows());
        if (gap < MIN_GAP || gap > MAX_GAP * rows) {
            return -1;
        }
        if (column.size() >= 2 && rows == 1) {
            Piece<T> above = column.get(column.size() - 2);
            if (above.rows() == 1 && Math.abs((above.y() - bottom.y()) - gap) > GAP_DRIFT) {
                return -1;
            }
        }
        return gap;
    }

    private static long cell(double x, double z) {
        return key((long) Math.floor(x / CELL), (long) Math.floor(z / CELL));
    }

    private static long key(long cx, long cz) {
        return cx << 32 ^ (cz & 0xffffffffL);
    }

    public static List<Window> translate(List<StyledText> rows, TranslationStore store) {
        if (rows == null || rows.size() < 2 || store == null) {
            return List.of();
        }
        List<Window> found = new ArrayList<>();
        search(rows, 0, rows.size(), store, found);
        found.sort(Comparator.comparingInt(Window::from));
        return List.copyOf(found);
    }

    private static void search(List<StyledText> rows, int lo, int hi, TranslationStore store,
                               List<Window> found) {
        for (int size = hi - lo; size >= 2; size--) {
            for (int from = lo; from + size <= hi; from++) {
                Window hit = window(rows, from, from + size, store);
                if (hit != null) {
                    found.add(hit);
                    search(rows, lo, from, store, found);
                    search(rows, from + size, hi, store, found);
                    return;
                }
            }
        }
    }

    private static Window window(List<StyledText> rows, int from, int to, TranslationStore store) {
        List<StyledText> part = rows.subList(from, to);
        Component block = LabelTranslator.translateStacked(joined(part), store);
        if (block == null) {
            return null;
        }
        List<Component> lines = lines(block);
        List<Component> split = new ArrayList<>(part.size());
        int at = 0;
        for (StyledText row : part) {
            int count = rowCount(row);
            if (at + count > lines.size()) {
                return null;
            }
            split.add(rejoin(lines.subList(at, at + count)));
            at += count;
        }
        return at == lines.size() ? new Window(from, to, block, List.copyOf(split)) : null;
    }

    public static String template(List<StyledText> rows) {
        return GlyphSplitter.toTemplate(joined(rows));
    }

    static StyledText joined(List<StyledText> rows) {
        return StyledText.join("\n", rows);
    }

    static int rowCount(StyledText text) {
        String plain = text.getString();
        int rows = 1;
        for (int i = plain.indexOf('\n'); i >= 0; i = plain.indexOf('\n', i + 1)) {
            rows++;
        }
        return rows;
    }

    static List<Component> lines(Component block) {
        List<MutableComponent> lines = new ArrayList<>();
        lines.add(Component.empty());
        Game.get().visit(block, (style, text) -> {
            String[] chunks = text.split("\n", -1);
            for (int i = 0; i < chunks.length; i++) {
                if (i > 0) {
                    lines.add(Component.empty());
                }
                if (!chunks[i].isEmpty()) {
                    lines.get(lines.size() - 1).append(Component.literal(chunks[i]).withStyle(style));
                }
            }
            return Optional.empty();
        }, Style.EMPTY);
        return List.copyOf(lines);
    }

    private static Component rejoin(List<Component> lines) {
        if (lines.size() == 1) {
            return lines.get(0);
        }
        MutableComponent out = Component.empty();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) {
                out.append("\n");
            }
            out.append(lines.get(i));
        }
        return out;
    }
}
