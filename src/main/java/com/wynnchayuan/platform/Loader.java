package com.wynnchayuan.platform;

import java.util.Optional;
import java.util.stream.Stream;

public enum Loader {

    FABRIC("wynnchayuan-fabric-", "fabric.mod.json"),
    NEOFORGE("wynnchayuan-neoforge-", "META-INF/neoforge.mods.toml");

    private static final String LEGACY_PREFIX = "wynnchayuan-";
    private static final String JAR = ".jar";

    private final String assetPrefix;
    private final String descriptor;

    Loader(String assetPrefix, String descriptor) {
        this.assetPrefix = assetPrefix;
        this.descriptor = descriptor;
    }

    public String assetName(String version) {
        return assetName(version, GameLine.LEGACY);
    }

    public String assetName(String version, String line) {
        return assetPrefix + version + GameLine.assetSuffix(line) + JAR;
    }

    public String descriptor() {
        return descriptor;
    }

    public static Optional<String> versionOf(String fileName) {
        if (fileName == null || !fileName.endsWith(JAR)) {
            return Optional.empty();
        }
        return Stream.concat(Stream.of(values()).map(loader -> loader.assetPrefix), Stream.of(LEGACY_PREFIX))
                .filter(fileName::startsWith)
                .findFirst()
                .map(prefix -> GameLine.withoutSuffix(fileName.substring(prefix.length(), fileName.length() - JAR.length())))
                .filter(version -> !version.isEmpty());
    }
}
