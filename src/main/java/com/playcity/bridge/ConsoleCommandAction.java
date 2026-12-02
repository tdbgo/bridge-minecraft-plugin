package com.playcity.bridge;

import com.playcity.bridge.api.BridgeAction;
import com.playcity.bridge.api.BridgeActionContext;
import com.playcity.bridge.api.BridgeActionRequest;
import com.playcity.bridge.api.BridgeActionResult;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

final class ConsoleCommandAction implements BridgeAction {
    private final Supplier<ConsoleCommandPolicy> policies;
    private final ConsoleCommandDispatcher dispatcher;

    ConsoleCommandAction(Supplier<ConsoleCommandPolicy> policies, ConsoleCommandDispatcher dispatcher) {
        this.policies = policies;
        this.dispatcher = dispatcher;
    }

    @Override
    public CompletableFuture<BridgeActionResult> execute(BridgeActionRequest request, BridgeActionContext context) {
        BridgeActionResult rejected = validate(request, policies.get());
        if (rejected != null) {
            return CompletableFuture.completedFuture(rejected);
        }
        return context.callSync(() -> {
            // A configuration reload can revoke access while this task waits for the server thread.
            ConsoleCommandPolicy policy = policies.get();
            BridgeActionResult rechecked = validate(request, policy);
            if (rechecked != null) {
                return rechecked;
            }
            ConsoleCommandOutput output = new ConsoleCommandOutput(policy.maxOutputLines(), policy.maxOutputChars());
            boolean dispatched = false;
            boolean failed = false;
            ConsoleCommandOutput.Snapshot snapshot;
            try {
                dispatched = dispatcher.dispatch(policy.command(request.payload()), output);
            } catch (RuntimeException exception) {
                // Do not expose exception messages or log command arguments: either can contain secrets.
                failed = true;
            } finally {
                snapshot = output.finish();
            }
            Map<String, Object> data = Map.of(
                "dispatched", dispatched,
                "output", snapshot.lines(),
                "outputTruncated", snapshot.truncated(),
                "outputScope", "dispatch",
                "completedAt", Instant.now().toString()
            );
            if (failed) {
                return BridgeActionResult.failure(500, "console_command_failed", "Console command dispatch failed.", data);
            }
            return dispatched ? BridgeActionResult.success(data)
                : BridgeActionResult.failure(404, "console_command_not_found", "Console command was not found.", data);
        });
    }

    private static BridgeActionResult validate(BridgeActionRequest request, ConsoleCommandPolicy policy) {
        if (!policy.enabled()) {
            return BridgeActionResult.failure(503, "console_command_disabled", "Console command action is disabled.");
        }
        String command = policy.command(request.payload());
        if (command.isEmpty()) {
            return BridgeActionResult.failure(400, "invalid_console_command", "A bounded, single-line command is required; unsupported fields are not allowed.");
        }
        if (!policy.allows(command)) {
            return BridgeActionResult.failure(403, "console_command_forbidden", "Console command is not allowed by server policy.");
        }
        return null;
    }
}
