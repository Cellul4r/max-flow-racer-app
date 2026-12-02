package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;

/**
 * A player's stored moves plus two bookmarks: {@code head}, where the player is
 * now, and {@code tail}, the furthest step on the visible line Start -> ... ->
 * tail (both empty = Start, the original residual graph). Steps after the head
 * are undone and can be redone; steps off the line are abandoned and never
 * return (FR-073, NFR-017). Steps are append-only and keep the player's snapshot
 * exactly as typed, so going back restores it exactly (FR-072).
 *
 * <p>Immutable: every change returns a new history. A class rather than a record
 * because it protects "head is always on the line", which a public record
 * constructor could not. It only navigates; revisions, modes, and retries
 * belong to {@link PlayerAttempt}, and it never checks whether a move is right.
 */
public final class AttemptHistory {
    private final PlayerSnapshot start;
    private final Map<StepId, AugmentationStep> steps;
    private final Optional<StepId> head;
    private final Optional<StepId> tail;

    private AttemptHistory(PlayerSnapshot start, Map<StepId, AugmentationStep> steps,
            Optional<StepId> head, Optional<StepId> tail) {
        this.start = start;
        this.steps = Collections.unmodifiableMap(steps);
        this.head = head;
        this.tail = tail;
    }

    public static AttemptHistory start(FlowNetwork network) {
        if (network == null) {
            throw new IllegalArgumentException("Flow network must not be null");
        }
        return new AttemptHistory(PlayerSnapshot.initial(network), new LinkedHashMap<>(),
                Optional.empty(), Optional.empty());
    }

    public Optional<StepId> head() {
        return head;
    }

    public Optional<StepId> tail() {
        return tail;
    }

    /** The snapshot the player sees: the head step's, or the original residual graph at Start. */
    public PlayerSnapshot headSnapshot() {
        return head.map(id -> steps.get(id).snapshot()).orElse(start);
    }

    public AugmentationStep step(StepId id) {
        AugmentationStep step = id == null ? null : steps.get(id);
        if (step == null) {
            throw new IllegalArgumentException("Unknown step: " + id);
        }
        return step;
    }

    /** Every stored step in creation order, abandoned ones included (for the record and persistence). */
    public Collection<AugmentationStep> allSteps() {
        return steps.values();
    }

    /** Adds a move after the head with the snapshot exactly as typed; it becomes both head and tail. */
    public AttemptHistory append(AugmentationMove move) {
        if (move == null) {
            throw new IllegalArgumentException("Move must not be null");
        }
        StepId id = new StepId(steps.size() + 1);
        Map<StepId, AugmentationStep> next = new LinkedHashMap<>(steps);
        next.put(id, new AugmentationStep(id, head, move, headSnapshot().withEdits(move.edits())));
        return new AttemptHistory(start, next, Optional.of(id), Optional.of(id));
    }

    /** Moves the head to Start (empty) or any other step on the visible line; the tail stays. */
    public AttemptHistory moveTo(Optional<StepId> target) {
        if (target == null) {
            throw new IllegalArgumentException("Target must not be null");
        }
        if (target.equals(head)) {
            throw new HistoryActionRejectedException("You are already at that move.");
        }
        if (target.isPresent() && !line().contains(target.get())) {
            throw new HistoryActionRejectedException("That move is not in your history.");
        }
        return new AttemptHistory(start, steps, target, tail);
    }

    /** Moves to the head's parent; the undone step stays on the line for Redo. */
    public AttemptHistory undo() {
        if (head.isEmpty()) {
            throw new HistoryActionRejectedException("Nothing to undo.");
        }
        return moveTo(steps.get(head.get()).parent());
    }

    /** Moves one step from the head towards the tail. */
    public AttemptHistory redo() {
        if (head.equals(tail)) {
            throw new HistoryActionRejectedException("Nothing to redo.");
        }
        List<StepId> line = line();
        int next = head.map(line::indexOf).orElse(-1) + 1;
        return moveTo(Optional.of(line.get(next)));
    }

    /** Head and tail go back to Start, which clears Redo; every stored step is kept. */
    public AttemptHistory restart() {
        if (head.isEmpty() && tail.isEmpty()) {
            throw new HistoryActionRejectedException("Nothing to restart.");
        }
        return new AttemptHistory(start, steps, Optional.empty(), Optional.empty());
    }

    public List<HistoryEntry> visibleHistory() {
        List<StepId> line = line();
        int headIndex = head.map(line::indexOf).orElse(-1);
        List<HistoryEntry> entries = new ArrayList<>();
        for (int i = 0; i < line.size(); i++) {
            StepId id = line.get(i);
            entries.add(new HistoryEntry(i + 1, id, steps.get(id).move(), i == headIndex, i > headIndex));
        }
        return List.copyOf(entries);
    }

    /** The moves from Start to the head, in order: what a final answer is marked against. */
    public List<AugmentationMove> activeMoves() {
        List<StepId> line = line();
        int headIndex = head.map(line::indexOf).orElse(-1);
        return line.subList(0, headIndex + 1).stream().map(id -> steps.get(id).move()).toList();
    }

    private List<StepId> line() {
        List<StepId> line = new ArrayList<>();
        for (Optional<StepId> at = tail; at.isPresent(); at = steps.get(at.get()).parent()) {
            line.add(at.get());
        }
        Collections.reverse(line);
        return line;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof AttemptHistory history && start.equals(history.start)
                && steps.equals(history.steps) && head.equals(history.head) && tail.equals(history.tail);
    }

    @Override
    public int hashCode() {
        return Objects.hash(start, steps, head, tail);
    }
}
