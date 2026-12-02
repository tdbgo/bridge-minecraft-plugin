package com.playcity.bridge;

import java.util.function.Consumer;
import net.kyori.adventure.text.Component;

@FunctionalInterface
interface ConsoleCommandDispatcher {
    boolean dispatch(String command, Consumer<Component> feedback);
}
