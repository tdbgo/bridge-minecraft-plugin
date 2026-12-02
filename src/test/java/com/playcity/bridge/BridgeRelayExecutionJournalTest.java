package com.playcity.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.playcity.bridge.api.BridgeActionResult;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BridgeRelayExecutionJournalTest {
    private static final String FINGERPRINT_A = "a".repeat(64);
    private static final String FINGERPRINT_B = "b".repeat(64);

    @TempDir
    Path tempDirectory;

    @Test
    void preservesConsoleFailureFeedbackAcrossRestart() throws IOException {
        Path path = tempDirectory.resolve("console-executions.json");
        long now = System.currentTimeMillis();
        BridgeRelayExecutionJournal journal = BridgeRelayExecutionJournal.open(path, 300_000L, 128);
        journal.claim("console.1", FINGERPRINT_A, now);
        Map<String, Object> data = Map.of("dispatched", false, "output", List.of("Before failure"));
        journal.complete("console.1", BridgeActionResult.failure(500, "console_command_failed", "Dispatch failed", data), now);
        BridgeRelayExecutionJournal reopened = BridgeRelayExecutionJournal.open(path, 300_000L, 128);
        BridgeRelayExecutionJournal.Claim replay = reopened.claim("console.1", FINGERPRINT_A, now + 1);
        assertEquals(BridgeRelayExecutionJournal.ClaimState.REPLAY, replay.state());
        assertEquals("console_command_failed", replay.result().code());
        assertEquals(data, replay.result().data());
    }

    @Test
    void preservesCompletedResultAcrossRestart() throws IOException {
        Path path = tempDirectory.resolve("relay-executions.json");
        long now = System.currentTimeMillis();
        BridgeRelayExecutionJournal journal = BridgeRelayExecutionJournal.open(path, 300_000L, 128);
        assertEquals(
            BridgeRelayExecutionJournal.ClaimState.OWNER,
            journal.claim("maps.move.1", FINGERPRINT_A, now).state()
        );
        journal.complete("maps.move.1", BridgeActionResult.success(Map.of("accepted", true)), now + 1_000L);

        BridgeRelayExecutionJournal reopened = BridgeRelayExecutionJournal.open(path, 300_000L, 128);
        BridgeRelayExecutionJournal.Claim replay = reopened.claim("maps.move.1", FINGERPRINT_A, now + 2_000L);

        assertEquals(BridgeRelayExecutionJournal.ClaimState.REPLAY, replay.state());
        assertEquals(true, replay.result().data().get("accepted"));
        assertEquals(
            BridgeRelayExecutionJournal.ClaimState.CONFLICT,
            reopened.claim("maps.move.1", FINGERPRINT_B, now + 2_000L).state()
        );
    }

    @Test
    void doesNotRepeatInterruptedExecutionAfterRestart() throws IOException {
        Path path = tempDirectory.resolve("relay-executions.json");
        long now = System.currentTimeMillis();
        BridgeRelayExecutionJournal journal = BridgeRelayExecutionJournal.open(path, 300_000L, 128);
        journal.claim("maps.move.2", FINGERPRINT_A, now);

        BridgeRelayExecutionJournal reopened = BridgeRelayExecutionJournal.open(path, 300_000L, 128);
        BridgeRelayExecutionJournal.Claim claim = reopened.claim("maps.move.2", FINGERPRINT_A, now + 1_000L);

        assertEquals(BridgeRelayExecutionJournal.ClaimState.OUTCOME_UNKNOWN, claim.state());
        assertNull(claim.result());
    }
}
