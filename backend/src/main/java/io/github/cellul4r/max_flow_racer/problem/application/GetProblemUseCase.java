package io.github.cellul4r.max_flow_racer.problem.application;

import io.github.cellul4r.max_flow_racer.problem.application.gateway.LoadProblemGateway;
import io.github.cellul4r.max_flow_racer.problem.domain.SavedProblem;

/** Reads one owned saved problem; unowned ones are reported as missing. */
public final class GetProblemUseCase {
    private final LoadProblemGateway gateway;

    public GetProblemUseCase(LoadProblemGateway gateway) {
        if (gateway == null) {
            throw new IllegalArgumentException("Load problem gateway must not be null");
        }
        this.gateway = gateway;
    }

    public SavedProblem execute(long ownerId, long problemId) {
        requirePositive(ownerId, "Owner ID");
        requirePositive(problemId, "Problem ID");
        return gateway.findByIdAndOwnerId(problemId, ownerId)
                .orElseThrow(ProblemNotFoundException::new);
    }

    private static void requirePositive(long id, String name) {
        if (id <= 0) {
            throw new InvalidProblemRequestException(name + " must be positive");
        }
    }
}
