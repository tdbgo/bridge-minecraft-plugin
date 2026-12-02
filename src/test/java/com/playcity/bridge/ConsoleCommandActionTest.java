package com.playcity.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.playcity.bridge.api.BridgeActionContext;
import com.playcity.bridge.api.BridgeActionRequest;
import com.playcity.bridge.api.BridgeActionResult;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

class ConsoleCommandActionTest {
    private static final ConsoleCommandPolicy ENABLED = new ConsoleCommandPolicy(true, List.of("dynmap radiusrender"), 1024, 100, 16384);

    @Test
    void dispatchesOnServerContextAndReturnsPlainFeedback() {
        RecordingContext context = new RecordingContext();
        AtomicReference<String> dispatched = new AtomicReference<>();
        ConsoleCommandAction action = new ConsoleCommandAction(() -> ENABLED, (command, feedback) -> {
            assertTrue(context.runningSync);
            dispatched.set(command);
            feedback.accept(Component.text("Render queued", NamedTextColor.GREEN));
            return true;
        });

        BridgeActionResult result = action.execute(request(" /DYNMAP radiusrender World 0 0 100 "), context).join();

        assertTrue(result.ok());
        assertEquals(1, context.calls);
        assertEquals("dynmap radiusrender World 0 0 100", dispatched.get());
        assertEquals(true, result.data().get("dispatched"));
        assertEquals(List.of("Render queued"), result.data().get("output"));
        assertEquals(false, result.data().get("outputTruncated"));
        assertEquals("dispatch", result.data().get("outputScope"));
    }

    @Test
    void rejectsDisabledForbiddenAndMalformedRequestsBeforeScheduling() {
        AtomicInteger dispatches = new AtomicInteger();
        ConsoleCommandAction action = new ConsoleCommandAction(() -> ENABLED, (command, feedback) -> {
            dispatches.incrementAndGet();
            return true;
        });
        RecordingContext context = new RecordingContext();
        for (String command : List.of("stop", "dynmap radiusrenderall", "dynmap:dynmap radiusrender", "execute run dynmap radiusrender")) {
            BridgeActionResult result = action.execute(request(command), context).join();
            assertEquals("console_command_forbidden", result.code(), command);
        }
        for (String command : List.of("", "//dynmap radiusrender", "dynmap radiusrender\nstop", "dynmap radiusrender\r", "dynmap\tradiusrender", "dynmap radiusrender\u2028stop", "x".repeat(1025))) {
            BridgeActionResult result = action.execute(request(command), context).join();
            assertEquals("invalid_console_command", result.code(), command);
        }
        assertEquals("invalid_console_command", action.execute(
            new BridgeActionRequest("test", "minecraft.console_command", Map.of("command", 12)), context).join().code());
        assertEquals("invalid_console_command", action.execute(
            new BridgeActionRequest("test", "minecraft.console_command", Map.of("command", "dynmap radiusrender", "asPlayer", "admin")), context).join().code());
        assertEquals("invalid_console_command", action.execute(
            new BridgeActionRequest("test", "minecraft.console_command", Map.of("command", "dynmap radiusrender", "source", Map.of("invalid", true))), context).join().code());
        ConsoleCommandAction disabled = new ConsoleCommandAction(
            () -> new ConsoleCommandPolicy(false, List.of("dynmap"), 1024, 100, 16384),
            (command, feedback) -> { throw new AssertionError("Disabled action dispatched"); }
        );
        assertEquals("console_command_disabled", disabled.execute(request("dynmap radiusrender"), context).join().code());
        assertEquals(0, context.calls);
        assertEquals(0, dispatches.get());
    }

    @Test
    void rechecksPolicyAfterWaitingForServerThread() {
        AtomicReference<ConsoleCommandPolicy> policy = new AtomicReference<>(ENABLED);
        ConsoleCommandAction action = new ConsoleCommandAction(policy::get, (command, feedback) -> {
            throw new AssertionError("Revoked command dispatched");
        });
        RecordingContext context = new RecordingContext();
        context.beforeSync = () -> policy.set(new ConsoleCommandPolicy(true, List.of(), 1024, 100, 16384));

        assertEquals("console_command_forbidden", action.execute(request("dynmap radiusrender"), context).join().code());
        assertEquals(1, context.calls);
    }

    @Test
    void retainsFeedbackWhenDispatchFailsWithoutExposingException() {
        ConsoleCommandAction missing = new ConsoleCommandAction(() -> ENABLED, (command, feedback) -> {
            feedback.accept(Component.text("Unknown command"));
            return false;
        });
        BridgeActionResult notFound = missing.execute(request("dynmap radiusrender"), new RecordingContext()).join();
        assertEquals(404, notFound.status());
        assertEquals("console_command_not_found", notFound.code());
        assertEquals(List.of("Unknown command"), notFound.data().get("output"));

        ConsoleCommandAction failing = new ConsoleCommandAction(() -> ENABLED, (command, feedback) -> {
            feedback.accept(Component.text("Before failure"));
            throw new IllegalStateException("private diagnostic secret");
        });
        BridgeActionResult failed = failing.execute(request("dynmap radiusrender"), new RecordingContext()).join();
        assertEquals(500, failed.status());
        assertEquals("console_command_failed", failed.code());
        assertEquals(List.of("Before failure"), failed.data().get("output"));
        assertFalse(BridgeJson.resultToJson(failed, "test").toString().contains("private diagnostic secret"));
    }

    @Test
    void boundsFeedbackAndDiscardsLateMessages() {
        AtomicReference<Consumer<Component>> callback = new AtomicReference<>();
        ConsoleCommandPolicy policy = new ConsoleCommandPolicy(true, List.of("dynmap"), 1024, 2, 20);
        ConsoleCommandAction action = new ConsoleCommandAction(() -> policy, (command, feedback) -> {
            callback.set(feedback);
            feedback.accept(Component.text("one\r\ntwo\nthree"));
            return true;
        });
        BridgeActionResult result = action.execute(request("dynmap radiusrender"), new RecordingContext()).join();
        assertEquals(List.of("one", "two"), result.data().get("output"));
        assertEquals(true, result.data().get("outputTruncated"));
        callback.get().accept(Component.text("late"));
        assertEquals(List.of("one", "two"), result.data().get("output"));

        ConsoleCommandOutput output = new ConsoleCommandOutput(10, 3);
        output.accept(Component.text("ab\uD83D\uDE00z"));
        assertEquals(List.of("ab"), output.finish().lines());
        assertTrue(output.finish().truncated());

        ConsoleCommandOutput closed = new ConsoleCommandOutput(10, 100);
        closed.accept(Component.text("now"));
        closed.finish();
        closed.accept(Component.text("late"));
        assertEquals(List.of("now"), closed.finish().lines());
        assertFalse(closed.finish().truncated());

        ConsoleCommandOutput total = new ConsoleCommandOutput(10, 5);
        total.accept(Component.text("abc"));
        total.accept(Component.text("def"));
        assertEquals(List.of("abc", "de"), total.finish().lines());
        assertTrue(total.finish().truncated());
    }

    private static BridgeActionRequest request(String command) {
        return new BridgeActionRequest("console.test.1", "minecraft.console_command", Map.of("command", command));
    }

    private static final class RecordingContext implements BridgeActionContext {
        private int calls;
        private boolean runningSync;
        private Runnable beforeSync = () -> {};

        @Override
        public Plugin plugin() {
            return null;
        }

        @Override
        public <T> CompletableFuture<T> callSync(Callable<T> callable) {
            calls++;
            beforeSync.run();
            runningSync = true;
            try {
                return CompletableFuture.completedFuture(callable.call());
            } catch (Exception exception) {
                return CompletableFuture.failedFuture(exception);
            } finally {
                runningSync = false;
            }
        }
    }
}
