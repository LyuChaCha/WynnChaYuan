package com.wynnchayuan.platform;

import java.util.Optional;
import java.util.regex.Pattern;

public final class GameLine {

    public static final String LEGACY = "1.21.11";

    private static final String SUFFIX = "+mc";

    private GameLine() {}

    public static Optional<String> current() {
        try {
            return Platform.get().modVersion("minecraft").map(GameLine::of).filter(line -> !line.isEmpty());
        } catch (Throwable t) {
            return Optional.empty();
        }
    }

    public static String of(String minecraft) {
        if (minecraft == null) {
            return "";
        }
        String version = minecraft.strip();
        if (version.startsWith("1.")) {
            return version;
        }
        String[] parts = version.split("[.\\-+ ]", -1);
        return parts.length >= 2 ? parts[0] + "." + parts[1] : version;
    }

    public static String assetSuffix(String line) {
        return LEGACY.equals(line) ? "" : SUFFIX + line;
    }

    public static String withoutSuffix(String version) {
        int at = version.indexOf(SUFFIX);
        return at < 0 ? version : version.substring(0, at);
    }

    public static boolean accepts(String minecraftDependency, String line) {
        if (minecraftDependency == null || line == null || line.isEmpty()) {
            return false;
        }
        return Pattern.compile("(?<![0-9.])" + Pattern.quote(line) + "(?![0-9])").matcher(minecraftDependency).find();
    }
}
