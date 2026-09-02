package com.playcity.bridge;

import com.playcity.bridge.api.BridgeAction;
import com.playcity.bridge.api.BridgeActionContext;
import com.playcity.bridge.api.BridgeActionRequest;
import com.playcity.bridge.api.BridgeActionResult;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

final class PlayerLocationsAction implements BridgeAction {
    static final int MAX_PLAYERS = 5_000;

    private static final Set<String> REQUEST_FIELDS = Set.of("requestId", "action", "source");
    private static final Pattern SOURCE_PATTERN = Pattern.compile("^[A-Za-z0-9_.:-]{1,128}$");
    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[A-Za-z0-9_]{1,16}$");
    private static final Pattern WORLD_KEY_PATTERN = Pattern.compile("^[a-z0-9_.-]+:[a-z0-9_./-]+$");

    private final PlayerLocationsResolver resolver;

    PlayerLocationsAction(PlayerLocationsResolver resolver) {
        this.resolver = resolver;
    }

    @Override
    public CompletableFuture<BridgeActionResult> execute(
        BridgeActionRequest request,
        BridgeActionContext context
    ) {
        Map<String, Object> payload = request.payload();
        if (hasUnsupportedField(payload) || !validOptionalSource(payload.get("source"))) {
            return CompletableFuture.completedFuture(BridgeActionResult.failure(
                400,
                "invalid_player_locations_payload",
                "Player locations payload contains an unsupported or invalid field."
            ));
        }
        return context.callSync(() -> resultFor(resolver.findOnlinePlayers()));
    }

    private static BridgeActionResult resultFor(Iterable<PlayerLocationSnapshot> snapshots) {
        List<Map<String, Object>> players = new ArrayList<>();
        boolean truncated = false;
        if (snapshots != null) {
            for (PlayerLocationSnapshot snapshot : snapshots) {
                if (!valid(snapshot)) {
                    continue;
                }
                if (players.size() >= MAX_PLAYERS) {
                    truncated = true;
                    break;
                }
                Map<String, Object> player = new LinkedHashMap<>();
                player.put("uuid", snapshot.uuid().toString());
                player.put("username", snapshot.username());
                player.put("world", snapshot.world());
                player.put("worldKey", snapshot.worldKey());
                player.put("x", snapshot.x());
                player.put("y", snapshot.y());
                player.put("z", snapshot.z());
                players.add(player);
            }
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("count", players.size());
        data.put("truncated", truncated);
        data.put("players", players);
        return BridgeActionResult.success(data);
    }

    private static boolean valid(PlayerLocationSnapshot snapshot) {
        return snapshot != null
            && snapshot.uuid() != null
            && validText(snapshot.world(), 128)
            && snapshot.worldKey() != null
            && snapshot.worldKey().length() <= 255
            && WORLD_KEY_PATTERN.matcher(snapshot.worldKey()).matches()
            && snapshot.username() != null
            && USERNAME_PATTERN.matcher(snapshot.username()).matches()
            && Double.isFinite(snapshot.x())
            && Double.isFinite(snapshot.y())
            && Double.isFinite(snapshot.z());
    }

    private static boolean validText(String value, int maxLength) {
        return value != null
            && !value.isBlank()
            && value.length() <= maxLength
            && value.codePoints().noneMatch(Character::isISOControl);
    }

    private static boolean hasUnsupportedField(Map<String, ?> payload) {
        return payload.keySet().stream().anyMatch(key -> !REQUEST_FIELDS.contains(key));
    }

    private static boolean validOptionalSource(Object element) {
        if (element == null) {
            return true;
        }
        return element instanceof String value && SOURCE_PATTERN.matcher(value.trim()).matches();
    }
}
