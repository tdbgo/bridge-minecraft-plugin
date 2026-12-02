package com.playcity.bridge;

import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.Server;

final class BukkitConsoleCommandDispatcher implements ConsoleCommandDispatcher {
    private final Server server;

    BukkitConsoleCommandDispatcher(Server server) {
        this.server = server;
    }

    @Override
    public boolean dispatch(String command, Consumer<Component> feedback) {
        return server.dispatchCommand(server.createCommandSender(feedback), command);
    }
}
