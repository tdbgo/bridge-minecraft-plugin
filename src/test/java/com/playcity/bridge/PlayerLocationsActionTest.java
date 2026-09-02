package com.playcity.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.playcity.bridge.api.BridgeActionContext;
import com.playcity.bridge.api.BridgeActionRequest;
import com.playcity.bridge.api.BridgeActionResult;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

final class PlayerLocationsActionTest {
    @Test
    void returnsValidatedOnlineSnapshotOnSyncContext() {
        UUID uuid = UUID.fromString("33333333-3333-4333-8333-333333333333");
        PlayerLocationsAction action = new PlayerLocationsAction(() -> List.of(
            new PlayerLocationSnapshot(uuid, "CurrentName", "block16", "minecraft:overworld", 1.25, 64.0, -2.5)
        ));
        RecordingContext context = new RecordingContext();

        BridgeActionResult result = action.execute(request(basePayload()), context).join();

        assertTrue(result.ok());
        assertEquals(200, result.status());
        assertEquals(1, context.syncCalls.get());
        assertEquals(1, result.data().get("count"));
        assertEquals(false, result.data().get("truncated"));
        List<?> players = (List<?>) result.data().get("players");
        Map<?, ?> player = (Map<?, ?>) players.get(0);
        assertEquals(uuid.toString(), player.get("uuid"));
        assertEquals("CurrentName", player.get("username"));
        assertEquals("block16", player.get("world"));
        assertEquals("minecraft:overworld", player.get("worldKey"));
        assertEquals(1.25, player.get("x"));
        assertEquals(64.0, player.get("y"));
        assertEquals(-2.5, player.get("z"));
    }

    @Test
    void boundsSnapshotAtFiveThousandPlayers() {
        List<PlayerLocationSnapshot> snapshots = new ArrayList<>();
        for (int index = 0; index <= PlayerLocationsAction.MAX_PLAYERS; index++) {
            snapshots.add(snapshot(index));
        }
        PlayerLocationsAction action = new PlayerLocationsAction(() -> snapshots);

        BridgeActionResult result = action.execute(request(basePayload()), new RecordingContext()).join();

        assertTrue(result.ok());
        assertEquals(PlayerLocationsAction.MAX_PLAYERS, result.data().get("count"));
        assertEquals(true, result.data().get("truncated"));
        assertEquals(PlayerLocationsAction.MAX_PLAYERS, ((List<?>) result.data().get("players")).size());
    }

    @Test
    void omitsMalformedSnapshots() {
        PlayerLocationsAction action = new PlayerLocationsAction(() -> List.of(
            snapshot(1),
            new PlayerLocationSnapshot(null, "CurrentName", "block16", "minecraft:overworld", 1, 2, 3),
            new PlayerLocationSnapshot(UUID.randomUUID(), "invalid-name", "block16", "minecraft:overworld", 1, 2, 3),
            new PlayerLocationSnapshot(UUID.randomUUID(), "CurrentName", "block16", "not a key", 1, 2, 3),
            new PlayerLocationSnapshot(UUID.randomUUID(), "CurrentName", "block16", "minecraft:overworld", Double.NaN, 2, 3)
        ));

        BridgeActionResult result = action.execute(request(basePayload()), new RecordingContext()).join();

        assertTrue(result.ok());
        assertEquals(1, result.data().get("count"));
        assertEquals(false, result.data().get("truncated"));
    }

    @Test
    void rejectsUnsupportedAndInvalidRequestFieldsBeforeScheduling() {
        AtomicInteger resolverCalls = new AtomicInteger();
        PlayerLocationsAction action = new PlayerLocationsAction(() -> {
            resolverCalls.incrementAndGet();
            return List.of();
        });
        RecordingContext context = new RecordingContext();

        Map<String, Object> unsupported = basePayload();
        unsupported.put("limit", 1);
        BridgeActionResult unsupportedResult = action.execute(request(unsupported), context).join();

        Map<String, Object> invalidSource = basePayload();
        invalidSource.put("source", "contains whitespace");
        BridgeActionResult invalidSourceResult = action.execute(request(invalidSource), context).join();

        assertFalse(unsupportedResult.ok());
        assertEquals(400, unsupportedResult.status());
        assertEquals("invalid_player_locations_payload", unsupportedResult.code());
        assertEquals("invalid_player_locations_payload", invalidSourceResult.code());
        assertEquals(0, context.syncCalls.get());
        assertEquals(0, resolverCalls.get());
    }

    private static PlayerLocationSnapshot snapshot(int index) {
        return new PlayerLocationSnapshot(
            new UUID(0L, index + 1L),
            "Player" + index,
            "block16",
            "minecraft:overworld",
            index,
            64.0,
            -index
        );
    }

    private static Map<String, Object> basePayload() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("requestId", "block.player.locations.1");
        payload.put("action", "minecraft.player_locations");
        payload.put("source", "block.player_locations");
        return payload;
    }

    private static BridgeActionRequest request(Map<String, ?> payload) {
        return new BridgeActionRequest(
            "block.player.locations.1",
            "minecraft.player_locations",
            payload
        );
    }

    private static final class RecordingContext implements BridgeActionContext {
        private final AtomicInteger syncCalls = new AtomicInteger();

        @Override
        public Plugin plugin() {
            return null;
        }

        @Override
        public <T> CompletableFuture<T> callSync(Callable<T> callable) {
            syncCalls.incrementAndGet();
            try {
                return CompletableFuture.completedFuture(callable.call());
            } catch (Exception exception) {
                CompletableFuture<T> failed = new CompletableFuture<>();
                failed.completeExceptionally(exception);
                return failed;
            }
        }
    }
}
