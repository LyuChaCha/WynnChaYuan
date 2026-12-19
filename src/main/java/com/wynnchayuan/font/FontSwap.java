package com.wynnchayuan.font;

import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.TrueTypeGlyphProvider;
import com.wynnchayuan.ModConfig;
import com.wynnchayuan.ModLog;
import com.wynnchayuan.NetworkGate;
import com.wynnchayuan.WynnChaYuan;
import com.wynnchayuan.translate.ErrorDebug;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.GlyphStitcher;
import net.minecraft.client.gui.font.providers.UnihexProvider;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;

public final class FontSwap {

    public enum State { OFF, READY, FAILED }

    public record Status(State state, String problem, String detail, int glyphs,
                         BundledFont.Region region, boolean regionFallback, double autoSize) {

        static final Status OFF = new Status(State.OFF, "", "", 0, null, false, FontFit.LINE_ADVANCE);

        static Status failed(String problem, String detail) {
            return new Status(State.FAILED, problem, detail == null ? "" : detail, 0, null, false,
                    FontFit.LINE_ADVANCE);
        }
    }

    private record Wish(String choice, BundledFont.Region region, FontTuning tuning, int oversample,
                        boolean paired) {}

    private static final Identifier DEFAULT_ID = FontDescription.DEFAULT.id();

    private static final String OURS = WynnChaYuan.MOD_ID;

    private static final Identifier ATLAS = Identifier.fromNamespaceAndPath(OURS, "font/swap");

    private static volatile Function<Identifier, List<GlyphProvider>> chains;

    private static volatile Active active;

    private static volatile Status status = Status.OFF;

    private static volatile boolean dirty = true;

    private static Wish built;

    private static String faceKey;

    private static FontFace face;

    private FontSwap() {}

    public static GlyphSource wrap(FontDescription description, GlyphSource base) {
        Active now = active;
        if (now == null || base == null || !(description instanceof FontDescription.Resource resource)) {
            return base;
        }
        return now.wrap(resource.id(), base);
    }

    public static void attach(Function<Identifier, List<GlyphProvider>> lookup) {
        chains = lookup;
        Active now = active;
        if (now != null) {
            now.forget();
        }
    }

    public static void optionsChanged() {
        Active now = active;
        if (now != null) {
            now.forget();
        }
    }

    public static void refresh() {
        dirty = true;
    }

    public static void reloadFile() {
        faceKey = null;
        FontCatalog.forget();
        dirty = true;
    }

    public static Status status() {
        return status;
    }

    public static void frame() {
        try {
            ModConfig config = WynnChaYuan.config();
            if (config == null) {
                return;
            }
            Wish wish = wish(config);
            if (!dirty && wish.equals(built)) {
                return;
            }
            dirty = false;
            built = wish;
            rebuild(wish);
        } catch (Throwable t) {
            ErrorDebug.note("FontSwap#frame", null, t);
            drop();
            status = Status.failed("read", t.getMessage());
        }
    }

    private static Wish wish(ModConfig config) {
        String choice = config.textFont();
        BundledFont.Region region = FontCatalog.SOURCE_HAN.equals(choice)
                ? BundledFont.region(WynnChaYuan.language()) : null;
        int scale = Minecraft.getInstance().getWindow().getGuiScale();
        return new Wish(choice, region, config.fontTuning(choice), Math.max(1, Math.min(8, scale)),
                config.textFontPaired());
    }

    private static void rebuild(Wish wish) {
        drop();
        if (wish.choice() == null || wish.choice().isEmpty()) {
            status = Status.OFF;
            return;
        }
        Path configDir = WynnChaYuan.configDir();
        BundledFont.Region used = null;
        String key;
        byte[] data;
        String label;
        if (FontCatalog.SOURCE_HAN.equals(wish.choice())) {
            used = BundledFont.usable(wish.region(), configDir);
            if (used != wish.region()
                    && BundledFont.phase(wish.region(), configDir) != BundledFont.Phase.DOWNLOADING
                    && NetworkGate.online()) {
                BundledFont.startDownload(wish.region(), configDir, FontSwap::reloadFile);
            }
            key = wish.choice() + "/" + used;
            label = "Source Han Sans " + used;
            data = key.equals(faceKey) ? null : BundledFont.bytes(used, configDir).orElse(null);
            if (data == null && !key.equals(faceKey)) {
                status = Status.failed("missing", label);
                return;
            }
        } else {
            Optional<FontCatalog.Entry> entry = FontCatalog.find(configDir, wish.choice());
            if (entry.isEmpty()) {
                status = Status.failed("gone", wish.choice().substring(FontCatalog.FILE.length()));
                return;
            }
            FontCatalog.Entry file = entry.get();
            if (!file.usable()) {
                status = Status.failed(file.problem().name().toLowerCase(Locale.ROOT), file.name());
                return;
            }
            key = wish.choice();
            label = file.name();
            data = null;
            if (!key.equals(faceKey)) {
                try {
                    data = Files.readAllBytes(file.file());
                } catch (Exception e) {
                    ErrorDebug.note("FontSwap#rebuild", file.name(), e);
                    status = Status.failed("unreadable", file.name());
                    return;
                }
            }
        }
        try {
            boolean opened = !key.equals(faceKey);
            if (opened) {
                face = FontFace.open(data, label);
                faceKey = key;
            }
            Active made = new Active(face, wish);
            active = made;
            int glyphs = made.defaultLane().map(GlyphLane::size).orElse(0);
            status = new Status(State.READY, glyphs == 0 ? "nocjk" : "", label, glyphs, used,
                    used != null && used != wish.region(), face.fit.autoSize());
            if (opened) {
                ModLog.info("譯文字型換成 " + label + "（" + glyphs + " 個中日韓字）");
            }
        } catch (FontFace.Unusable e) {
            faceKey = null;
            face = null;
            status = Status.failed(e.reason, e.detail);
            ModLog.warn("字型 " + label + " 讀不進來，維持原本的字: " + e.getMessage());
        }
    }

    private static void drop() {
        Active old = active;
        active = null;
        if (old != null) {
            old.close();
        }
    }

    static IntSet takeover(IntSet ours, List<GlyphProvider> chain, Predicate<GlyphProvider> replaceable) {
        Map<GlyphProvider, IntSet> supported = new IdentityHashMap<>();
        IntSet out = new IntOpenHashSet();
        ours.forEach((int cp) -> {
            if (!CjkText.swappable(cp)) {
                return;
            }
            for (GlyphProvider p : chain) {
                if (supported.computeIfAbsent(p, GlyphProvider::getSupportedGlyphs).contains(cp)) {
                    if (replaceable.test(p)) {
                        out.add(cp);
                    }
                    return;
                }
            }
            out.add(cp);
        });
        return out;
    }

    private static final class Active {

        private final FontFace face;
        private final Wish wish;
        private final double size;
        private final GlyphStitcher stitcher;
        private final Map<Double, TrueTypeGlyphProvider> providers = new ConcurrentHashMap<>();
        private final Map<Identifier, Optional<GlyphLane>> lanes = new ConcurrentHashMap<>();
        private final Map<GlyphSource, GlyphSource> wrapped = new ConcurrentHashMap<>();
        private volatile boolean closed;

        Active(FontFace face, Wish wish) throws FontFace.Unusable {
            this.face = face;
            this.wish = wish;
            this.size = wish.tuning().sizeOr(face.fit.autoSize());
            this.stitcher = new GlyphStitcher(Minecraft.getInstance().getTextureManager(), ATLAS);
            provider(size);
        }

        GlyphSource wrap(Identifier id, GlyphSource base) {
            if (closed) {
                return base;
            }
            Optional<GlyphLane> lane = lanes.computeIfAbsent(id, this::lane);
            if (lane.isEmpty()) {
                return base;
            }
            return wrapped.computeIfAbsent(base, lane.get()::over);
        }

        Optional<GlyphLane> defaultLane() {
            return lanes.computeIfAbsent(DEFAULT_ID, this::lane);
        }

        void forget() {
            lanes.clear();
            wrapped.clear();
        }

        private Optional<GlyphLane> lane(Identifier id) {
            Function<Identifier, List<GlyphProvider>> lookup = chains;
            if (lookup == null || closed) {
                return Optional.empty();
            }
            try {
                if (id.equals(DEFAULT_ID)) {
                    TrueTypeGlyphProvider ours = provider(size);
                    float dy = FontFit.snap(face.fit.autoShift(size, FontFit.LINE_CENTRE)
                            + wish.tuning().offset(), wish.oversample());
                    IntSet takes = takeover(ours.getSupportedGlyphs(), lookup.apply(id),
                            p -> p instanceof UnihexProvider);
                    return Optional.of(new GlyphLane(ours, stitcher, dy, takes));
                }
                if (!wish.paired() || !OURS.equals(id.getNamespace())) {
                    return Optional.empty();
                }
                Optional<CjkText.PairedRow> row = pairedRow(id);
                if (row.isEmpty()) {
                    return Optional.empty();
                }
                double rowSize = row.get().size();
                double scaled = FontFit.clampSize(size * rowSize / FontFit.LINE_ADVANCE);
                TrueTypeGlyphProvider ours = provider(scaled);
                float dy = FontFit.snap(row.get().shiftY()
                        + face.fit.autoShift(scaled, FontFit.fusionCentre(rowSize))
                        + wish.tuning().offset(), wish.oversample());
                IntSet takes = takeover(ours.getSupportedGlyphs(), lookup.apply(id),
                        p -> p instanceof TrueTypeGlyphProvider);
                return Optional.of(new GlyphLane(ours, stitcher, dy, takes));
            } catch (Exception e) {
                ErrorDebug.note("FontSwap#lane", id.toString(), e);
                return Optional.empty();
            }
        }

        private TrueTypeGlyphProvider provider(double px) throws FontFace.Unusable {
            TrueTypeGlyphProvider known = providers.get(px);
            if (known != null) {
                return known;
            }
            synchronized (providers) {
                known = providers.get(px);
                if (known == null) {
                    known = face.provider(px, wish.oversample());
                    providers.put(px, known);
                }
                return known;
            }
        }

        void close() {
            closed = true;
            forget();
            try {
                stitcher.close();
            } catch (RuntimeException e) {
                ErrorDebug.note("FontSwap#close", null, e);
            }
            providers.values().forEach(p -> {
                try {
                    p.close();
                } catch (RuntimeException e) {
                    ErrorDebug.note("FontSwap#close", null, e);
                }
            });
            providers.clear();
        }
    }

    private static Optional<CjkText.PairedRow> pairedRow(Identifier id) {
        Identifier file = Identifier.fromNamespaceAndPath(id.getNamespace(), "font/" + id.getPath() + ".json");
        try {
            var resource = Minecraft.getInstance().getResourceManager().getResource(file);
            if (resource.isEmpty()) {
                return Optional.empty();
            }
            try (Reader in = new InputStreamReader(resource.get().open(), StandardCharsets.UTF_8)) {
                return CjkText.pairedRow(in);
            }
        } catch (Exception e) {
            ErrorDebug.note("FontSwap#pairedRow", id.toString(), e);
            return Optional.empty();
        }
    }
}
