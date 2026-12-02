package com.playcity.bridge;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.bukkit.configuration.file.FileConfiguration;

record ConsoleCommandPolicy(
    boolean enabled,
    List<String> allowedPrefixes,
    int maxCommandLength,
    int maxOutputLines,
    int maxOutputChars
) {
    private static final Set<String> FIELDS = Set.of("requestId", "action", "source", "command");

    ConsoleCommandPolicy {
        allowedPrefixes = List.copyOf(allowedPrefixes);
    }

    static ConsoleCommandPolicy from(FileConfiguration config) {
        int maxLength = clamp(config.getInt("actions.consoleCommand.maxCommandLength", 1024), 1, 4096);
        List<String> prefixes = config.getStringList("actions.consoleCommand.allowedPrefixes").stream()
            .map(value -> normalize(value, maxLength))
            .filter(value -> !value.isEmpty())
            .distinct()
            .toList();
        return new ConsoleCommandPolicy(
            config.getBoolean("actions.consoleCommand.enabled", false),
            prefixes,
            maxLength,
            clamp(config.getInt("actions.consoleCommand.maxOutputLines", 100), 1, 256),
            clamp(config.getInt("actions.consoleCommand.maxOutputChars", 16384), 1, 32768)
        );
    }

    String command(Map<String, ?> payload) {
        if (!FIELDS.containsAll(payload.keySet()) || !(payload.get("command") instanceof String value)) {
            return "";
        }
        if (payload.containsKey("source") && (!(payload.get("source") instanceof String source)
            || !source.matches("[A-Za-z0-9_.:-]{1,128}"))) {
            return "";
        }
        return normalize(value, maxCommandLength);
    }

    boolean allows(String command) {
        return allowedPrefixes.stream().anyMatch(prefix -> command.equals(prefix) || command.startsWith(prefix + " "));
    }

    private static String normalize(String value, int maxLength) {
        if (value == null || value.length() > maxLength + 1) {
            return "";
        }
        // Reject line breaks even at the edges: a request always contains exactly one command.
        if (value.codePoints().anyMatch(codePoint -> Character.isISOControl(codePoint)
            || codePoint == 0x2028 || codePoint == 0x2029)) {
            return "";
        }
        String command = value.trim();
        if (command.startsWith("/")) {
            command = command.substring(1);
        }
        if (command.isEmpty() || command.length() > maxLength) {
            return "";
        }
        int space = command.indexOf(' ');
        String label = (space < 0 ? command : command.substring(0, space)).toLowerCase(Locale.ROOT);
        if (!label.matches("[a-z0-9_.-]+(?::[a-z0-9_.-]+)?")) {
            return "";
        }
        // Bukkit command labels are case-insensitive; plugin arguments are not necessarily so.
        return label + (space < 0 ? "" : command.substring(space));
    }

    private static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
