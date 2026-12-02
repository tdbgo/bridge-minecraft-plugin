package com.playcity.bridge;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

final class ConsoleCommandOutput implements Consumer<Component> {
    record Snapshot(List<String> lines, boolean truncated) {
    }

    private final int maxLines;
    private final int maxChars;
    private final List<String> lines = new ArrayList<>();
    private int chars;
    private boolean truncated;
    private boolean closed;

    ConsoleCommandOutput(int maxLines, int maxChars) {
        this.maxLines = maxLines;
        this.maxChars = maxChars;
    }

    @Override
    public synchronized void accept(Component component) {
        if (closed || truncated) {
            return;
        }
        String text = PlainTextComponentSerializer.plainText().serialize(component);
        int start = 0;
        while (start <= text.length()) {
            int remaining = maxChars - chars;
            if (lines.size() >= maxLines || remaining <= 0) {
                truncated = true;
                return;
            }
            int end = start;
            int limit = Math.min(text.length(), start + remaining);
            while (end < limit && text.charAt(end) != '\n' && text.charAt(end) != '\r') {
                end++;
            }
            boolean partial = end < text.length() && text.charAt(end) != '\n' && text.charAt(end) != '\r';
            if (partial && end > start && Character.isHighSurrogate(text.charAt(end - 1))
                && Character.isLowSurrogate(text.charAt(end))) {
                end--;
            }
            lines.add(text.substring(start, end));
            chars += end - start;
            if (partial) {
                truncated = true;
                return;
            }
            if (end == text.length()) {
                return;
            }
            start = end + 1;
            if (text.charAt(end) == '\r' && start < text.length() && text.charAt(start) == '\n') {
                start++;
            }
        }
    }

    synchronized Snapshot finish() {
        closed = true;
        return new Snapshot(List.copyOf(lines), truncated);
    }
}
