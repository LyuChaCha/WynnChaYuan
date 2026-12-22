package com.wynnchayuan.font;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.Reader;
import java.util.Optional;

public final class CjkText {

    public record PairedRow(double size, double shiftY) {}

    private CjkText() {}

    public static boolean swappable(int cp) {
        return (cp >= 0x2E80 && cp <= 0x9FFF)
                || (cp >= 0x1100 && cp <= 0x11FF)
                || (cp >= 0xA960 && cp <= 0xA97F)
                || (cp >= 0xAC00 && cp <= 0xD7FF)
                || (cp >= 0xF900 && cp <= 0xFAFF)
                || (cp >= 0xFE30 && cp <= 0xFE4F)
                || (cp >= 0xFF01 && cp <= 0xFFEF)
                || (cp >= 0x20000 && cp <= 0x3FFFF);
    }

    public static boolean latin(int cp) {
        return (cp >= 0x21 && cp <= 0x7E)
                || (cp >= 0xA1 && cp <= 0x24F && cp != 0xAD)
                || (cp >= 0x370 && cp <= 0x52F)
                || (cp >= 0x1E00 && cp <= 0x1EFF)
                || (cp >= 0x2010 && cp <= 0x2027)
                || (cp >= 0x2030 && cp <= 0x205E);
    }

    public static Optional<PairedRow> pairedRow(Reader json) {
        try {
            JsonElement root = JsonParser.parseReader(json);
            if (!root.isJsonObject() || !root.getAsJsonObject().has("providers")) {
                return Optional.empty();
            }
            for (JsonElement el : root.getAsJsonObject().getAsJsonArray("providers")) {
                if (!el.isJsonObject()) {
                    continue;
                }
                JsonObject p = el.getAsJsonObject();
                if (!"ttf".equals(text(p, "type")) || !text(p, "file").contains("fusion")) {
                    continue;
                }
                double size = p.has("size") ? p.get("size").getAsDouble() : 11.0;
                double shift = 0;
                if (p.has("shift") && p.get("shift").isJsonArray()) {
                    JsonArray xy = p.getAsJsonArray("shift");
                    if (xy.size() == 2) {
                        shift = xy.get(1).getAsDouble();
                    }
                }
                return Optional.of(new PairedRow(size, shift));
            }
        } catch (RuntimeException ignored) {
            return Optional.empty();
        }
        return Optional.empty();
    }

    private static String text(JsonObject o, String key) {
        JsonElement el = o.get(key);
        return el != null && el.isJsonPrimitive() ? el.getAsString() : "";
    }
}
