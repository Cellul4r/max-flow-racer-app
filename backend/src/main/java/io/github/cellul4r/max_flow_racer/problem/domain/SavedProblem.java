package io.github.cellul4r.max_flow_racer.problem.domain;

import java.time.Instant;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;

/**
 * A saved, immutable problem as its owner may see it. It deliberately carries
 * neither the owner ID nor the reference maximum flow: ownership is checked
 * before loading, and the reference flow is the answer, which stays private.
 * Any signed 64-bit requested seed is valid.
 */
public record SavedProblem(
        long id,
        Difficulty difficulty,
        long requestedSeed,
        String generatorVersion,
        Instant createdAt,
        FlowNetwork graph) {

    public SavedProblem {
        if (id <= 0) {
            throw new IllegalArgumentException("Saved problem ID must be positive: " + id);
        }
        if (difficulty == null) {
            throw new IllegalArgumentException("Saved problem difficulty must not be null");
        }
        if (generatorVersion == null || generatorVersion.isBlank()) {
            throw new IllegalArgumentException("Saved problem generator version must not be null or blank");
        }
        if (createdAt == null) {
            throw new IllegalArgumentException("Saved problem creation time must not be null");
        }
        if (graph == null) {
            throw new IllegalArgumentException("Saved problem graph must not be null");
        }
    }
}
