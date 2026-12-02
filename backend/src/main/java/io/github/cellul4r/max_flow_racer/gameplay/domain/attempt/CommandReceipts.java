package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.AttemptCommand;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.ClientActionId;

/**
 * Remembers the reply to every accepted action by its client action ID, so a
 * retry after a lost reply gets the same answer and changes nothing
 * (FR-111, NFR-012). Only idempotency lives here.
 */
final class CommandReceipts {
    private record Receipt(AttemptCommand command, AttemptResult reply) {
    }

    private final Map<ClientActionId, Receipt> receipts = new HashMap<>();

    /**
     * The earlier reply when this exact command was already accepted; empty for
     * a new action ID. A known ID with a different command is rejected.
     */
    Optional<AttemptResult> replay(AttemptCommand command) {
        if (command == null) {
            throw new IllegalArgumentException("Command must not be null");
        }
        Receipt receipt = receipts.get(command.clientActionId());
        if (receipt == null) {
            return Optional.empty();
        }
        if (!receipt.command().equals(command)) {
            throw new ClientActionIdReusedException();
        }
        return Optional.of(receipt.reply());
    }

    void record(AttemptCommand command, AttemptResult reply) {
        if (command == null || reply == null) {
            throw new IllegalArgumentException("Command and reply must not be null");
        }
        receipts.put(command.clientActionId(), new Receipt(command, reply));
    }
}
