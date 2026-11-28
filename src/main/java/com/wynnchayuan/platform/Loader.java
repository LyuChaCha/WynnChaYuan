package com.wynnchayuan.platform;

public enum Loader {

    FABRIC("wynnchayuan-", "fabric.mod.json"),
    NEOFORGE("wynnchayuan-neoforge-", "META-INF/neoforge.mods.toml");

    private final String assetPrefix;
    private final String descriptor;

    Loader(String assetPrefix, String descriptor) {
        this.assetPrefix = assetPrefix;
        this.descriptor = descriptor;
    }

    public String assetName(String version) {
        return assetPrefix + version + ".jar";
    }

    public String descriptor() {
        return descriptor;
    }
}
