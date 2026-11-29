package com.wynnchayuan;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.wynnchayuan.client.T;
import com.wynnchayuan.platform.Platform;
import net.minecraft.client.Minecraft;

final class ModCommands {

    private ModCommands() {}

    static volatile boolean openSettingsNextTick = false;

    static volatile boolean openPositionsNextTick = false;

    static void registerCommand() {
        Platform.get().registerCommands(ModCommands::register);
    }

    private static <S> void register(CommandDispatcher<S> dispatcher) {
        for (String name : new String[] {"wynnchayuan", "wcy"}) {
            dispatcher.register(LiteralArgumentBuilder.<S>literal(name)
                    .executes(context -> {
                        openSettingsNextTick = true;
                        return 1;
                    })
                    .then(LiteralArgumentBuilder.<S>literal("pos")
                            .executes(context -> {
                                openPositionsNextTick = true;
                                return 1;
                            }))
                    .then(LiteralArgumentBuilder.<S>literal("update")
                            .executes(context -> {
                                SelfUpdate.startFromChat(Minecraft.getInstance());
                                return 1;
                            }))
                    .then(LiteralArgumentBuilder.<S>literal("link")
                            .executes(context -> {
                                say("chat.link.usage");
                                return 1;
                            })
                            .then(RequiredArgumentBuilder.<S, String>argument("code", StringArgumentType.word())
                                    .executes(context -> {
                                        linkAccount(StringArgumentType.getString(context, "code"));
                                        return 1;
                                    }))));
        }
    }

    private static void linkAccount(String code) {
        say("chat.link.working");
        PresenceAccount.link(code, result -> Minecraft.getInstance().execute(() -> say(switch (result) {
            case DONE -> "chat.link.done";
            case BAD_CODE -> "chat.link.bad";
            case UNKNOWN_CODE -> "chat.link.unknown";
            case LOGIN_FAILED -> "chat.link.login";
            case FAILED -> "chat.link.failed";
            case OFF -> "chat.link.off";
        })));
    }

    private static void say(String key) {
        ModChat.say(Minecraft.getInstance(), T.c(key));
    }
}
