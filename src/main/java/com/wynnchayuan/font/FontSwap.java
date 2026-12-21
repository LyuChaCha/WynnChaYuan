package com.wynnchayuan.font;

import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.TrueTypeGlyphProvider;
import com.wynnchayuan.ModConfig;
import com.wynnchayuan.ModLog;
import com.wynnchayuan.NetworkGate;
import com.wynnchayuan.WynnChaYuan;
import com.wynnchayuan.game.Game;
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
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.IntPredicate;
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
                        boolean paired, String latin, FontTuning latinTuning) {}

    private record Loaded(FontFace face, String label, BundledFont.Region used, Status failure) {

        static Loaded failed(String problem, String detail) {
            return new Loaded(null, detail, null, Status.failed(problem, detail));
        }
    }

    static final int[] SHEET_PROBES = {'A', 'a', '0', 0xE9, 0x416, 0x3B1, 0x1EC7, 0x2014};

    private static final Identifier DEFAULT_ID = FontDescription.DEFAULT.id();

    private static final String OURS = WynnChaYuan.MOD_ID;

    private static final Identifier ATLAS = Identifier.fromNamespaceAndPath(OURS, "font/swap");

    private static final Map<String, FontFace> FACES = new HashMap<>();

    private static volatile Function<Identifier, List<GlyphProvider>> chains;

    private static volatile Active active;

    private static volatile Status status = Status.OFF;

    private static volatile Status latinStatus = Status.OFF;

    private static volatile boolean dirty = true;

    private static volatile boolean reread;

    private static Wish built;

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
        reread = true;
        FontCatalog.forget();
        dirty = true;
    }

    public static Status status() {
        return status;
    }

    public static Status latinStatus() {
        return latinStatus;
    }

    public static void frame() {
        try {
            ModConfig config = WynnChaYuan.config();
            if (config == null) {
                return;
            }
            Wish wish = wish(config);
            if (dirty || !wish.equals(built)) {
                dirty = false;
                built = wish;
                rebuild(wish);
            }
            Active now = active;
            if (now != null) {
                now.tick();
            }
        } catch (Throwable t) {
            ErrorDebug.note("FontSwap#frame", null, t);
            drop();
            status = Status.failed("read", t.getMessage());
            latinStatus = Status.OFF;
        }
    }

    private static Wish wish(ModConfig config) {
        String choice = config.textFont();
        BundledFont.Region region = FontCatalog.SOURCE_HAN.equals(choice)
                ? BundledFont.region(WynnChaYuan.language()) : null;
        int scale = Minecraft.getInstance().getWindow().getGuiScale();
        String latin = config.latinFont();
        FontTuning latinTuning = FontCatalog.isFile(latin)
                ? config.fontTuning(FontCatalog.latinKey(latin)) : FontTuning.AUTO;
        return new Wish(choice, region, config.fontTuning(choice), Math.max(1, Math.min(8, scale)),
                config.textFontPaired(), latin, latinTuning);
    }

    private static void rebuild(Wish wish) {
        drop();
        if (reread) {
            reread = false;
            FACES.clear();
        }
        Path configDir = WynnChaYuan.configDir();
        Loaded cjk = FontCatalog.MINECRAFT.equals(wish.choice()) ? null : load(wish.choice(), wish.region(), configDir);
        Loaded latin = FontCatalog.isFile(wish.latin()) ? load(wish.latin(), null, configDir) : null;
        Set<FontFace> keep = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Loaded l : new Loaded[]{cjk, latin}) {
            if (l != null && l.face() != null) {
                keep.add(l.face());
            }
        }
        FACES.values().removeIf(f -> !keep.contains(f));
        FontFace cjkFace = cjk == null ? null : cjk.face();
        FontFace latinFace = latin == null ? null : latin.face();
        Status cjkFailed = cjk == null ? Status.OFF : cjk.failure();
        Status latinFailed = latin == null ? Status.OFF : latin.failure();
        if (cjkFace == null && latinFace == null) {
            status = cjkFailed;
            latinStatus = latinFailed;
            return;
        }
        try {
            Active made = new Active(cjkFace, latinFace, wish);
            active = made;
            made.defaultLane();
            if (cjkFace == null) {
                status = cjkFailed;
            } else {
                status = new Status(State.READY, made.cjkGlyphs == 0 ? "nocjk" : "", cjk.label(), made.cjkGlyphs,
                        cjk.used(), cjk.used() != null && cjk.used() != wish.region(), cjkFace.fit().autoSize());
            }
            if (latinFace != null) {
                latinStatus = new Status(State.READY, made.latinGlyphs == 0 ? "nolatin" : "", latin.label(),
                        made.latinGlyphs, null, false, latinFace.latinFit().autoSize());
            } else if (latin != null) {
                latinStatus = latinFailed;
            } else if (FontCatalog.FOLLOW.equals(wish.latin()) && made.latinGlyphs > 0) {
                latinStatus = new Status(State.READY, "", cjk.label(), made.latinGlyphs, null, false,
                        cjkFace.fit().autoSize());
            } else {
                latinStatus = Status.OFF;
            }
            ModLog.info("譯文字型換成 " + (cjkFace == null ? "原版" : cjk.label()) + "（" + made.cjkGlyphs
                    + " 個中日韓字），英文 " + (latinFace == null ? wish.latin() : latin.label()) + "（"
                    + made.latinGlyphs + " 字）");
        } catch (FontFace.Unusable e) {
            drop();
            FACES.clear();
            status = Status.failed(e.reason, e.detail);
            latinStatus = Status.OFF;
            ModLog.warn("字型讀不進來，維持原本的字: " + e.getMessage());
        }
    }

    private static Loaded load(String choice, BundledFont.Region region, Path configDir) {
        String key;
        String label;
        BundledFont.Region used = null;
        if (FontCatalog.SOURCE_HAN.equals(choice)) {
            used = BundledFont.usable(region, configDir);
            if (used != region && BundledFont.phase(region, configDir) != BundledFont.Phase.DOWNLOADING
                    && NetworkGate.online()) {
                BundledFont.startDownload(region, configDir, FontSwap::reloadFile);
            }
            key = choice + "/" + used;
            label = "Source Han Sans " + used;
        } else {
            Optional<FontCatalog.Entry> entry = FontCatalog.find(configDir, choice);
            if (entry.isEmpty()) {
                return Loaded.failed("gone", choice.substring(Math.min(choice.length(), FontCatalog.FILE.length())));
            }
            if (!entry.get().usable()) {
                return Loaded.failed(entry.get().problem().name().toLowerCase(Locale.ROOT), entry.get().name());
            }
            key = choice;
            label = entry.get().name();
        }
        FontFace known = FACES.get(key);
        if (known != null) {
            return new Loaded(known, label, used, null);
        }
        byte[] data;
        if (used != null) {
            data = BundledFont.bytes(used, configDir).orElse(null);
            if (data == null) {
                return Loaded.failed("missing", label);
            }
        } else {
            try {
                data = Files.readAllBytes(FontCatalog.find(configDir, choice).orElseThrow().file());
            } catch (Exception e) {
                ErrorDebug.note("FontSwap#load", label, e);
                return Loaded.failed("unreadable", label);
            }
        }
        try {
            FontFace face = FontFace.open(data, label);
            FACES.put(key, face);
            return new Loaded(face, label, used, null);
        } catch (FontFace.Unusable e) {
            ModLog.warn("字型 " + label + " 讀不進來，維持原本的字: " + e.getMessage());
            return new Loaded(null, label, used, Status.failed(e.reason, e.detail == null ? label : e.detail));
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
        return takeover(ours, CjkText::swappable, chain, replaceable);
    }

    static IntSet takeover(IntSet ours, IntPredicate script, List<GlyphProvider> chain,
                           Predicate<GlyphProvider> replaceable) {
        Map<GlyphProvider, IntSet> supported = new IdentityHashMap<>();
        IntSet out = new IntOpenHashSet();
        ours.forEach((int cp) -> {
            if (!script.test(cp)) {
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

    static IntSet latinTakeover(IntSet ours, List<GlyphProvider> chain, Predicate<GlyphProvider> fallback) {
        Set<GlyphProvider> sheets = textSheets(chain);
        return takeover(ours, CjkText::latin, chain, p -> sheets.contains(p) || fallback.test(p));
    }

    static Set<GlyphProvider> textSheets(List<GlyphProvider> chain) {
        Set<GlyphProvider> sheets = Collections.newSetFromMap(new IdentityHashMap<>());
        Map<GlyphProvider, IntSet> supported = new IdentityHashMap<>();
        for (int probe : SHEET_PROBES) {
            for (GlyphProvider p : chain) {
                if (supported.computeIfAbsent(p, GlyphProvider::getSupportedGlyphs).contains(probe)) {
                    sheets.add(p);
                    break;
                }
            }
        }
        return sheets;
    }

    static GlyphLane composeDefault(GlyphCache cjk, GlyphCache latin, boolean cjkLatin,
                                 List<GlyphProvider> chain, Predicate<GlyphProvider> fallback, int[] counts) {
        List<GlyphLane.Layer> layers = new ArrayList<>();
        IntSet latinTakes = new IntOpenHashSet();
        if (latin != null) {
            latinTakes = latinTakeover(latin.raster().supported(), chain, fallback);
            layers.add(new GlyphLane.Layer(latin, latinTakes));
        }
        int cjkCount = 0;
        int borrowed = 0;
        if (cjk != null) {
            IntSet takes = takeover(cjk.raster().supported(), CjkText::swappable, chain, fallback);
            cjkCount = takes.size();
            if (cjkLatin) {
                IntSet extra = latinTakeover(cjk.raster().supported(), chain, fallback);
                extra.removeAll(latinTakes);
                borrowed = extra.size();
                takes.addAll(extra);
            }
            layers.add(new GlyphLane.Layer(cjk, takes));
        }
        counts[0] = cjkCount;
        counts[1] = latinTakes.size() + borrowed;
        return new GlyphLane(layers);
    }

    private record CacheKey(GlyphRaster raster, float dy) {}

    private record RasterKey(FontFace face, double size) {}

    private static final class Active {

        private final FontFace cjkFace;
        private final FontFace latinFace;
        private final Wish wish;
        private final double cjkSize;
        private final double latinSize;
        private final GlyphStitcher stitcher;
        private final GlyphSheet sheet;
        private final Map<RasterKey, GlyphRaster> rasters = new HashMap<>();
        private final Map<CacheKey, GlyphCache> caches = new HashMap<>();
        private final Map<Identifier, Optional<GlyphLane>> lanes = new ConcurrentHashMap<>();
        private final Map<GlyphSource, GlyphSource> wrapped = new ConcurrentHashMap<>();
        private volatile boolean closed;
        private volatile int cjkGlyphs;
        private volatile int latinGlyphs;
        private FontWarmup warmup;

        Active(FontFace cjkFace, FontFace latinFace, Wish wish) throws FontFace.Unusable {
            this.cjkFace = cjkFace;
            this.latinFace = latinFace;
            this.wish = wish;
            this.cjkSize = cjkFace == null ? FontFit.LINE_ADVANCE : wish.tuning().sizeOr(cjkFace.fit().autoSize());
            this.latinSize = latinFace == null ? FontFit.LINE_ADVANCE
                    : wish.latinTuning().sizeOr(latinFace.latinFit().autoSize());
            this.stitcher = new GlyphStitcher(Minecraft.getInstance().getTextureManager(), ATLAS);
            this.sheet = (info, pixels) -> stitcher.stitch(info, Game.get().glyphBitmap(pixels));
            if (cjkFace != null) {
                raster(cjkFace, cjkSize);
            }
            if (latinFace != null) {
                raster(latinFace, latinSize);
            }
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

        void tick() {
            if (closed) {
                return;
            }
            if (warmup == null) {
                Optional<GlyphLane> lane = defaultLane();
                if (lane.isEmpty() || chains == null) {
                    return;
                }
                BundledFont.Region region = wish.region() != null ? wish.region()
                        : BundledFont.region(WynnChaYuan.language());
                warmup = new FontWarmup(lane.get(), FontWarmup.order(region));
                warmup.start();
            }
            warmup.frame();
        }

        private Optional<GlyphLane> lane(Identifier id) {
            Function<Identifier, List<GlyphProvider>> lookup = chains;
            if (lookup == null || closed) {
                return Optional.empty();
            }
            try {
                if (id.equals(DEFAULT_ID)) {
                    return Optional.of(buildDefault(lookup.apply(id)));
                }
                if (cjkFace == null || !wish.paired() || !OURS.equals(id.getNamespace())) {
                    return Optional.empty();
                }
                Optional<CjkText.PairedRow> row = pairedRow(id);
                if (row.isEmpty()) {
                    return Optional.empty();
                }
                double rowSize = row.get().size();
                double scaled = FontFit.clampSize(cjkSize * rowSize / FontFit.LINE_ADVANCE);
                GlyphRaster ours = raster(cjkFace, scaled);
                float dy = FontFit.snap(row.get().shiftY()
                        + cjkFace.fit().autoShift(scaled, FontFit.fusionCentre(rowSize))
                        + wish.tuning().offset(), wish.oversample());
                IntSet takes = takeover(ours.supported(), lookup.apply(id), p -> p instanceof TrueTypeGlyphProvider);
                return Optional.of(new GlyphLane(List.of(new GlyphLane.Layer(cache(ours, dy), takes))));
            } catch (Exception e) {
                ErrorDebug.note("FontSwap#lane", id.toString(), e);
                return Optional.empty();
            }
        }

        private GlyphLane buildDefault(List<GlyphProvider> chain) throws FontFace.Unusable {
            GlyphCache cjk = null;
            if (cjkFace != null) {
                float dy = FontFit.snap(cjkFace.fit().autoShift(cjkSize, FontFit.LINE_CENTRE)
                        + wish.tuning().offset(), wish.oversample());
                cjk = cache(raster(cjkFace, cjkSize), dy);
            }
            GlyphCache latin = null;
            if (latinFace != null) {
                float dy = FontFit.snap(latinFace.latinFit().autoShift(latinSize, FontFit.LINE_CENTRE)
                        + wish.latinTuning().offset(), wish.oversample());
                latin = cache(raster(latinFace, latinSize), dy);
            }
            int[] counts = new int[2];
            GlyphLane lane = composeDefault(cjk, latin, !FontCatalog.MINECRAFT.equals(wish.latin()), chain,
                    p -> p instanceof UnihexProvider, counts);
            cjkGlyphs = counts[0];
            latinGlyphs = counts[1];
            return lane;
        }

        private GlyphRaster raster(FontFace face, double size) throws FontFace.Unusable {
            synchronized (rasters) {
                RasterKey key = new RasterKey(face, size);
                GlyphRaster known = rasters.get(key);
                if (known == null) {
                    known = face.raster(size, wish.oversample());
                    rasters.put(key, known);
                }
                return known;
            }
        }

        private GlyphCache cache(GlyphRaster raster, float dy) {
            synchronized (caches) {
                return caches.computeIfAbsent(new CacheKey(raster, dy), k -> new GlyphCache(raster, dy, sheet));
            }
        }

        void close() {
            closed = true;
            if (warmup != null) {
                warmup.stop();
            }
            forget();
            try {
                stitcher.close();
            } catch (RuntimeException e) {
                ErrorDebug.note("FontSwap#close", null, e);
            }
            synchronized (rasters) {
                rasters.values().forEach(r -> {
                    try {
                        r.close();
                    } catch (RuntimeException e) {
                        ErrorDebug.note("FontSwap#close", null, e);
                    }
                });
                rasters.clear();
            }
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
