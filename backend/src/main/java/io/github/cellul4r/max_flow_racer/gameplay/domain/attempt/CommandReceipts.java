package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.AttemptCommand;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.ClientActionId;

/**
 * Remembers the reply to every accepted action by its client action ID, so a
 * retry after a lost reply gets the same answer and changes nothing
 * (FR-111, NFR-012). Only idempotency lives here. Receipts keep the order the
 * actions were accepted in, so they can be saved and restored as they were.
 */
final class CommandReceipts {
    private final Map<ClientActionId, CommandReceipt> receipts = new LinkedHashMap<>();

    /** Receipts as they were saved, in the order the actions were accepted; one per action ID. */
    static CommandReceipts restore(List<CommandReceipt> saved) {
        CommandReceipts receipts = new CommandReceipts();
        for (CommandReceipt receipt : saved) {
            ClientActionId id = receipt.command().clientActionId();
            if (receipts.receipts.putIfAbsent(id, receipt) != null) {
                throw new IllegalArgumentException("Saved receipts repeat action ID " + id.value());
            }
        }
        return receipts;
    }

    /**
     * The earlier reply when this exact command was already accepted; empty for
     * a new action ID. A known ID with a different command is rejected.
     */
    Optional<AttemptResult> replay(AttemptCommand command) {
        if (command == null) {
            throw new IllegalArgumentException("Command must not be null");
        }
        CommandReceipt receipt = receipts.get(command.clientActionId());
        if (receipt == null) {
            return Optional.empty();
        }
        if (!receipt.command().equals(command)) {
            throw new ClientActionIdReusedException();
        }
        return Optional.of(receipt.reply());
    }

    /** True when this exact command was accepted; a known ID with a different command is not. */
    boolean accepted(AttemptCommand command) {
        if (command == null) {
            throw new IllegalArgumentException("Command must not be null");
        }
        CommandReceipt receipt = receipts.get(command.clientActionId());
        return receipt != null && receipt.command().equals(command);
    }

    /** Every receipt, in the order the actions were accepted; read-only. */
    List<CommandReceipt> all() {
        return List.copyOf(receipts.values());
    }

    void record(AttemptCommand command, AttemptResult reply) {
        if (command == null || reply == null) {
            throw new IllegalArgumentException("Command and reply must not be null");
        }
        receipts.put(command.clientActionId(), new CommandReceipt(command, reply));
    }
}
