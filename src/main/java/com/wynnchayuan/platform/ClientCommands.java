package com.wynnchayuan.platform;

import com.mojang.brigadier.CommandDispatcher;

@FunctionalInterface
public interface ClientCommands {

    <S> void register(CommandDispatcher<S> dispatcher);
}
