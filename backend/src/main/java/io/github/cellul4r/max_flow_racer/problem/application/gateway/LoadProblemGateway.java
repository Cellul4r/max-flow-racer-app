package io.github.cellul4r.max_flow_racer.problem.application.gateway;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.problem.domain.SavedProblem;

/** Owner-scoped reads of saved, immutable problems. */
public interface LoadProblemGateway {

    /**
     * Returns empty for both missing problems and problems owned by someone
     * else, so a caller cannot tell them apart.
     */
    Optional<SavedProblem> findByIdAndOwnerId(long id, long ownerId);
}
