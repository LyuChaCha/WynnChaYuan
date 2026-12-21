package com.wynnchayuan.font;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.wynnchayuan.translate.ErrorDebug;
import it.unimi.dsi.fastutil.ints.IntArrayList;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

final class FontWarmup {

    static final String LIST = "/assets/wynnchayuan/font/text/warm.json";

    static final long RASTER_BUDGET = 8L << 20;

    static final int ATLAS_PAGES = 32;

    static final int PER_FRAME = 24;

    private static volatile Map<String, String> lists;

    private final GlyphLane lane;
    private final int[] order;
    private final Queue<Integer> pending = new ConcurrentLinkedQueue<>();
    private volatile boolean stopped;
    private volatile boolean drawn;

    FontWarmup(GlyphLane lane, int[] order) {
        this.lane = lane;
        this.order = order;
    }

    static int[] order(BundledFont.Region region) {
        IntArrayList out = new IntArrayList();
        for (int cp = 0x21; cp <= 0x7E; cp++) {
            out.add(cp);
        }
        String common = lists().getOrDefault(region == null ? "tc" : region.name().toLowerCase(Locale.ROOT), "");
        common.codePoints().forEach(out::add);
        return out.toIntArray();
    }

    static Map<String, String> lists() {
        Map<String, String> known = lists;
        if (known == null) {
            known = readLists();
            lists = known;
        }
        return known;
    }

    private static Map<String, String> readLists() {
        Map<String, String> out = new HashMap<>();
        try (InputStream in = FontWarmup.class.getResourceAsStream(LIST)) {
            if (in == null) {
                return out;
            }
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : root.entrySet()) {
                if (!e.getKey().startsWith("_") && e.getValue().isJsonPrimitive()) {
                    out.put(e.getKey(), e.getValue().getAsString());
                }
            }
        } catch (Exception e) {
            ErrorDebug.note("FontWarmup#readLists", null, e);
        }
        return out;
    }

    static int rasterLimit(int px) {
        long each = Math.max(1L, (long) px * px);
        return (int) Math.min(Integer.MAX_VALUE, RASTER_BUDGET / each);
    }

    static int uploadLimit(int px) {
        int across = Math.max(1, GlyphRaster.MAX_PIXELS / Math.max(1, px + 1));
        return ATLAS_PAGES * across * across;
    }

    void start() {
        Thread worker = new Thread(this::prepareAll, "WynnChaYuan font warmup");
        worker.setDaemon(true);
        worker.setPriority(Thread.MIN_PRIORITY);
        worker.start();
    }

    void prepareAll() {
        Map<GlyphCache, int[]> counts = new IdentityHashMap<>();
        try {
            for (int cp : order) {
                if (stopped) {
                    return;
                }
                GlyphCache cache = lane.cacheFor(cp).orElse(null);
                if (cache == null) {
                    continue;
                }
                int px = cache.raster().pixelSize();
                int[] seen = counts.computeIfAbsent(cache, c -> new int[2]);
                if (seen[0] >= rasterLimit(px)) {
                    continue;
                }
                cache.prepare(cp);
                seen[0]++;
                if (seen[1] < uploadLimit(px)) {
                    pending.add(cp);
                    seen[1]++;
                }
            }
        } catch (RuntimeException e) {
            ErrorDebug.note("FontWarmup#prepareAll", null, e);
        } finally {
            drawn = true;
        }
    }

    int frame() {
        int done = 0;
        while (done < PER_FRAME && !stopped) {
            Integer cp = pending.poll();
            if (cp == null) {
                break;
            }
            lane.cacheFor(cp).ifPresent(cache -> cache.upload(cp));
            done++;
        }
        return done;
    }

    boolean finished() {
        return drawn && pending.isEmpty();
    }

    void stop() {
        stopped = true;
        pending.clear();
    }
}
