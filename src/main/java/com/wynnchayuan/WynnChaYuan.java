package com.wynnchayuan;

import com.mojang.blaze3d.platform.InputConstants;
import com.wynnchayuan.capture.CaptureStore;
import com.wynnchayuan.capture.CardDump;
import com.wynnchayuan.capture.ConversationPartner;
import com.wynnchayuan.capture.DialogueProbe;
import com.wynnchayuan.capture.OwnOutputs;
import com.wynnchayuan.capture.PlaceNames;
import com.wynnchayuan.capture.Whereabouts;
import com.wynnchayuan.client.ChatLogButton;
import com.wynnchayuan.client.MarketPicker;
import com.wynnchayuan.client.SettingsScreen;
import com.wynnchayuan.font.FontCatalog;
import com.wynnchayuan.game.Game;
import com.wynnchayuan.listener.ActionBarListener;
import com.wynnchayuan.listener.BadgeListener;
import com.wynnchayuan.listener.CaptureListener;
import com.wynnchayuan.listener.ChatListener;
import com.wynnchayuan.listener.MarketListener;
import com.wynnchayuan.listener.RenderListener;
import com.wynnchayuan.listener.ScoreboardListener;
import com.wynnchayuan.listener.TitleListener;
import com.wynnchayuan.listener.TrackerListener;
import com.wynnchayuan.listener.WorldReset;
import com.wynnchayuan.platform.Platform;
import com.wynnchayuan.render.Boxes;
import com.wynnchayuan.render.DialogueStartLog;
import com.wynnchayuan.render.DialogueTint;
import com.wynnchayuan.render.FpsLog;
import com.wynnchayuan.render.ThirdPartyLiterals;
import com.wynnchayuan.render.ThirdPartySections;
import com.wynnchayuan.render.TooltipDebug;
import com.wynnchayuan.translate.ErrorDebug;
import com.wynnchayuan.translate.FlowedDebug;
import com.wynnchayuan.translate.Languages;
import com.wynnchayuan.translate.LayoutDebug;
import com.wynnchayuan.translate.LineDebug;
import com.wynnchayuan.translate.NameplateProbe;
import com.wynnchayuan.translate.RemoteSync;
import com.wynnchayuan.translate.StarterFiles;
import com.wynnchayuan.translate.TranslationCache;
import com.wynnchayuan.translate.TranslationStore;
import com.wynnchayuan.translate.TranslationUpdate;
import com.wynntils.core.WynntilsMod;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.nio.file.Path;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class WynnChaYuan {

    public static final String MOD_ID = "wynnchayuan";
    public static final String MOD_NAME = "WynnChaYuan";

    public static String version() {
        return Platform.get().modVersion(MOD_ID).orElse("?");
    }

    private static CaptureStore store;
    private static volatile CaptureListener listener;
    private static ScheduledExecutorService flusher;
    static ModConfig config;
    static TranslationStore translations;
    static KeyMapping openSettingsKey;

    static KeyMapping screenshotKey;

    static KeyMapping hidePanelsKey;

    static Path configDir;

    static volatile String language = Languages.DEFAULT;

    public static CaptureStore store() {
        return store;
    }

    public static Path configDir() {
        return configDir;
    }

    public static KeyMapping screenshotKey() {
        return screenshotKey;
    }

    public static KeyMapping hidePanelsKey() {
        return hidePanelsKey;
    }

    public static ModConfig config() {
        return config;
    }

    public static TranslationStore translations() {
        return translations;
    }

    public static void start() {
        Platform platform = Platform.get();
        Path dir = platform.configDir().resolve(MOD_ID);
        configDir = dir;
        ConfigFolder.tidy(dir);
        TranslationCache.modVersion = version();
        store = new CaptureStore(dir.resolve("captured.json"));
        config = new ModConfig(dir.resolve("config.json"));
        NetworkGate.use(config);
        CardDump.init(dir.resolve(CardDump.FILE));
        DialogueTint.init(dir.resolve(DialogueTint.FILE), language);
        ThirdPartySections.load(dir);
        TranslationUpdate.registerCommand();
        ThirdPartyLiterals.load(dir);
        if (config.debugDumps()) {
            Path debug = ConfigFolder.debugDir(dir);
            TooltipDebug.init(debug.resolve("tooltip-debug.json"));
            Boxes.init(debug.resolve("overlay-debug.txt"));
            LineDebug.init(debug.resolve("line-debug.txt"));
            NameplateProbe.init(debug);
            LayoutDebug.init(debug.resolve("layout-debug.txt"));
            FlowedDebug.init(debug);
            DialogueProbe.init(debug);
            DialogueStartLog.init(debug);
            FpsLog.init(debug);
        }
        ErrorDebug.into(dir);
        FontCatalog.prepare(dir);
        Releases.init();

        language = Languages.pick(config.language(), LanguageLayers.gameLanguage());
        Languages.migrateFlat(dir, language);
        Path trDir = Languages.dir(dir, language);
        TranslationCache.syncsFromGitHub = config.source() == ModConfig.Source.GITHUB;
        TranslationCache.prepare(trDir, language);
        String underneath = LanguageLayers.fallbackLanguage();
        if (underneath != null) {
            TranslationCache.prepare(Languages.dir(dir, underneath), underneath);
        }
        translations = new TranslationStore();
        translations.setNameMode(config.itemNames());
        translations.setPageNameMode(config.pageNames());
        translations.setAbilityNamesWithOriginal(config.abilityNamesOriginal());
        translations.setStatsOriginal(config.statsOriginal());
        store.knowsTranslations(LanguageLayers::alreadyTranslated);
        store.knowsSources(LanguageLayers::alreadyCollected);
        store.knowsWhere(Whereabouts::now);
        store.knowsLonger(t -> translations.hasLonger(t));
        store.knowsPlayerFrames(t -> translations.nameFrames().framesName(t));
        store.knowsHousing(Whereabouts::onHousing);
        OwnOutputs.buildAsync(dir);
        LanguageLayers.loadLayers();

        // CLIENT_STARTED 之前，跟隨遊戲語言的玩家語言還沒定

        // Wynntils event bus 在 WynntilsMod.init() 才建立
        platform.onClientStarted(client -> registerWithWynntils());
        platform.onClientStarted(ModKeys::releaseOldDefaultKeys);

        platform.onClientStarted(client -> {
            LanguageLayers.settleAutoLanguage();
            store.useLanguage(language);
            ModNetwork.startNetworked();
        });

        try {
            ModKeys.registerKeyBind();
        } catch (Throwable t) {
            ModLog.info("按鍵註冊失敗，其餘功能照常："
                    + t);
        }
        try {
            ModCommands.registerCommand();
        } catch (Throwable t) {
            ModLog.info("指令註冊失敗，其餘功能照常：" + t);
        }
        try {
            platform.onEntityClicked(ConversationPartner::clicked);
            platform.onBlockClicked(ConversationPartner::blockClicked);
        } catch (Throwable t) {
            ModLog.info("點擊監聽註冊失敗，說話者只看名牌：" + t);
        }

        platform.onDisconnect(client -> client.execute(WorldReset::reset));

        platform.afterScreenInit(screen -> {
            platform.screen(screen).afterRender(
                    (graphics, mx, my, delta) ->
                            RenderListener.renderAfterScreen(graphics, mx, my));
            // KeyMapping.consumeClick() 只在沒有畫面時有事件
        });
        platform.addHud(
                Identifier.fromNamespaceAndPath(MOD_ID, "dialogue"),
                (graphics, tickCounter) -> RenderListener.renderHud(graphics));

        flusher = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, MOD_ID + "-flush");
            t.setDaemon(true);
            return t;
        });
        flusher.scheduleWithFixedDelay(WynnChaYuan::tick, 1, 1, TimeUnit.SECONDS);
        flusher.scheduleWithFixedDelay(WynnChaYuan::flushQuietly, 30, 30, TimeUnit.SECONDS);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            flushQuietly();
            ModLog.info("已收集 " + store.size() + " 條字串");
            SelfUpdate.applyPending();
        }, MOD_ID + "-shutdown"));

        ModLog.info("就緒，輸出於 " + dir.resolve("captured.json"));
        ModLog.info("譯文 " + translations.size() + " 條（"
                + translations.loadedFiles() + " 個檔案），/wcy 開啟設定");
        ModLog.info("地名清單 "
                + PlaceNames.size() + " 筆（不翻譯，原樣保留）");
    }

    private static void flushQuietly() {
        try {
            store.flush();
        } catch (Throwable t) {
            ModLog.warn("captured.json 寫入失敗: " + t);
        }
        try {
            CardDump.flush();
        } catch (Throwable t) {
            ModLog.warn(""
                    + CardDump.FILE + " 寫入失敗: " + t);
        }
        try {
            DialogueTint.flush();
        } catch (Throwable t) {
            ModLog.warn(""
                    + DialogueTint.FILE + " 寫入失敗: " + t);
        }
    }

    public static String language() {
        return language;
    }

    private static void tick() {
        CaptureListener l = listener;
        if (l != null) {
            try {
                l.flushSettled();
            } catch (Throwable t) {
                ModLog.warn("flushSettled 失敗: " + t);
            }
        }
    }

    private static void registerWithWynntils() {
        if (!Platform.get().isModLoaded("wynntils")) {
            ModLog.info("找不到 Wynntils，停用收集功能");
            return;
        }
        try {
            listener = new CaptureListener();
            WynntilsMod.registerEventListener(listener);
            RenderListener render = new RenderListener();
            WynntilsMod.registerEventListener(render);
            Game.get().onItemTooltip(render::onTooltip);
            WynntilsMod.registerEventListener(new ActionBarListener());
            WynntilsMod.registerEventListener(new TrackerListener());
            WynntilsMod.registerEventListener(new ScoreboardListener());
            WynntilsMod.registerEventListener(new BadgeListener());
            WynntilsMod.registerEventListener(new ChatListener());
            WynntilsMod.registerEventListener(new TitleListener());
            WynntilsMod.registerEventListener(new MarketListener());
            Platform.get().rewriteOutgoingChat(MarketListener::rewrite);
            MarketPicker.register();
            ChatLogButton.register();
            ModLog.info("已掛上 Wynntils 事件，開始收集");
        } catch (Throwable t) {
            ModLog.warn("掛載失敗，停用收集功能: " + t);
        }
    }
}
