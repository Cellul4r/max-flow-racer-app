package io.github.cellul4r.max_flow_racer.gameplay.domain.move;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure.MoveStructureChecker;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdge;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualNetworkFactory;

/**
 * The player's own residual graph: every forward and backward edge of the
 * problem with the number the player entered, never corrected (FR-055, FR-062).
 *
 * <p>A class rather than a record because it protects a rule a public record
 * constructor could not: it always holds exactly the problem's residual edges,
 * each non-negative, in a stable order. It is created only from the problem's
 * starting residual graph and changed only through {@link #withEdits}, which
 * returns a new snapshot. It still compares by value, so Undo can be checked
 * against the exact earlier snapshot.
 */
public final class PlayerSnapshot {
    private final Map<ResidualEdgeId, Integer> capacities;

    private PlayerSnapshot(Map<ResidualEdgeId, Integer> capacities) {
        this.capacities = Collections.unmodifiableMap(capacities);
    }

    /** The starting residual graph G0: forward edges at their capacity, backward edges at zero. */
    public static PlayerSnapshot initial(FlowNetwork network) {
        if (network == null) {
            throw new IllegalArgumentException("Flow network must not be null");
        }
        Map<ResidualEdgeId, Integer> capacities = new LinkedHashMap<>();
        for (ResidualEdge edge : new ResidualNetworkFactory().createInitialEdges(network)) {
            capacities.put(edge.id(), edge.capacity());
        }
        return new PlayerSnapshot(capacities);
    }

    /**
     * A new snapshot with each edited residual edge set exactly to the typed
     * number; every other edge keeps its value and this snapshot is unchanged.
     * {@link MoveStructureChecker} runs first, so an edge outside the problem or
     * a negative number here is a programming error.
     */
    public PlayerSnapshot withEdits(List<ResidualEdit> edits) {
        if (edits == null) {
            throw new IllegalArgumentException("Edits must not be null");
        }
        Map<ResidualEdgeId, Integer> next = new LinkedHashMap<>(capacities);
        for (ResidualEdit edit : edits) {
            if (!next.containsKey(edit.residualEdge())) {
                throw new IllegalArgumentException(
                        "Edited residual edge is not part of this problem: " + edit.residualEdge());
            }
            if (edit.capacity() < 0) {
                throw new IllegalArgumentException("Residual capacity must not be negative: " + edit.capacity());
            }
            next.put(edit.residualEdge(), edit.capacity());
        }
        return new PlayerSnapshot(next);
    }

    public int capacityOf(ResidualEdgeId id) {
        Integer capacity = id == null ? null : capacities.get(id);
        if (capacity == null) {
            throw new IllegalArgumentException("Residual edge is not part of this problem: " + id);
        }
        return capacity;
    }

    /** Every residual edge with the player's number, in the problem's stable order; read-only. */
    public Map<ResidualEdgeId, Integer> capacities() {
        return capacities;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof PlayerSnapshot snapshot && capacities.equals(snapshot.capacities);
    }

    @Override
    public int hashCode() {
        return capacities.hashCode();
    }

    @Override
    public String toString() {
        return "PlayerSnapshot" + capacities;
    }
}
