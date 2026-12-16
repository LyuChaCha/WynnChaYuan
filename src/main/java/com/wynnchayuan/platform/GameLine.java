package com.wynnchayuan.platform;

import com.wynnchayuan.game.Game;

import java.util.Optional;
import java.util.regex.Pattern;

public final class GameLine {

    public static final String LEGACY = "1.21.11";

    private static final String SUFFIX = "+mc";

    private GameLine() {}

    public static Optional<String> current() {
        try {
            return Optional.ofNullable(Game.get().line()).filter(line -> !line.isEmpty());
        } catch (Throwable t) {
            return Optional.empty();
        }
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
