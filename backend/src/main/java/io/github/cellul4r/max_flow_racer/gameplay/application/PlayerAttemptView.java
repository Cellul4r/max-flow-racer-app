package io.github.cellul4r.max_flow_racer.gameplay.application;

import java.util.List;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayerAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.HistoryEntry;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.StepId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;

/**
 * What the player sees of their attempt after a reload (NFR-009, FR-103): the
 * round's graph to draw (owner, 2026-12-19: this read is the only place a
 * player gets it, and only once the round has started), the revision and head
 * their next action must send, the status, the mode, their
 * exact snapshot (wrong Challenge values included, FR-071), the visible move
 * list, and the number of wrong final answers (FR-083). Like every reply, it
 * says nothing about whether a move was right (FR-075). A read-only copy, so
 * whoever shows it cannot act on the attempt.
 */
public record PlayerAttemptView(long revision, AttemptStatus status, GameMode mode, FlowNetwork network,
        Optional<StepId> head, PlayerSnapshot snapshot, List<HistoryEntry> history, int incorrectFinalSubmissions) {

    public PlayerAttemptView {
        if (status == null || mode == null || network == null || head == null || snapshot == null
                || history == null) {
            throw new IllegalArgumentException("Status, mode, network, head, snapshot, and history must not be null");
        }
        if (revision < 0 || incorrectFinalSubmissions < 0) {
            throw new IllegalArgumentException("Revision and incorrect final submissions must not be negative");
        }
        history = List.copyOf(history);
    }

    static PlayerAttemptView of(PlayerAttempt attempt) {
        return new PlayerAttemptView(attempt.revision(), attempt.status(), attempt.mode(), attempt.network(),
                attempt.head(), attempt.currentSnapshot(), attempt.visibleHistory(),
                attempt.incorrectFinalSubmissions());
    }
}
