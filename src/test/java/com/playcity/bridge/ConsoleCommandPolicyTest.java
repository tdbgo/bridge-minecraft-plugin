package com.playcity.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class ConsoleCommandPolicyTest {
    @Test
    void existingConfigurationsLeaveConsoleDisabledAndDenyEveryCommand() {
        ConsoleCommandPolicy policy = BridgeConfig.from(new YamlConfiguration(), Path.of(".")).consoleCommandPolicy();
        assertFalse(policy.enabled());
        assertFalse(policy.allows("dynmap radiusrender world 0 0 100"));
        assertEquals(1024, policy.maxCommandLength());
        assertEquals(100, policy.maxOutputLines());
        assertEquals(16384, policy.maxOutputChars());
    }

    @Test
    void matchesOnlyExplicitPrefixesAtSpaceBoundaries() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("actions.consoleCommand.enabled", true);
        config.set("actions.consoleCommand.allowedPrefixes", List.of("/DYNMAP radiusrender", "*", "bad\nrule", "//invalid"));
        ConsoleCommandPolicy policy = ConsoleCommandPolicy.from(config);
        assertTrue(policy.enabled());
        assertEquals(List.of("dynmap radiusrender"), policy.allowedPrefixes());
        assertTrue(policy.allows(policy.command(Map.of("command", "/DYNMAP radiusrender World 0 0 100"))));
        assertTrue(policy.allows("dynmap radiusrender"));
        assertFalse(policy.allows("dynmap radiusrenderall"));
        assertFalse(policy.allows("dynmap fullrender"));
        assertFalse(policy.allows("dynmap RadiusRender"));
        assertFalse(policy.allows("dynmap:dynmap radiusrender"));
    }

    @Test
    void clampsConfiguredResourceLimits() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("actions.consoleCommand.maxCommandLength", 999999);
        config.set("actions.consoleCommand.maxOutputLines", 999999);
        config.set("actions.consoleCommand.maxOutputChars", 999999);
        ConsoleCommandPolicy policy = ConsoleCommandPolicy.from(config);
        assertEquals(4096, policy.maxCommandLength());
        assertEquals(256, policy.maxOutputLines());
        assertEquals(32768, policy.maxOutputChars());
        config.set("actions.consoleCommand.maxOutputChars", -1);
        assertEquals(1, ConsoleCommandPolicy.from(config).maxOutputChars());
    }
}
