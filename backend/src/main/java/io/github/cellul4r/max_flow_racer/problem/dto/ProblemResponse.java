package io.github.cellul4r.max_flow_racer.problem.dto;

import java.time.Instant;

import io.github.cellul4r.max_flow_racer.problem.domain.SavedProblem;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.dto.GenerateProblemPreviewResponse.Graph;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A saved problem as its owner sees it. There is no owner ID and no reference
 * maximum flow, which is the answer and stays private. The seed is a string
 * because JavaScript loses precision on 64-bit integers.
 */
public record ProblemResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Difficulty difficulty,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String requestedSeed,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String generatorVersion,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Graph graph) {

    public static ProblemResponse from(SavedProblem problem) {
        return new ProblemResponse(
                problem.id(),
                problem.difficulty(),
                String.valueOf(problem.requestedSeed()),
                problem.generatorVersion(),
                problem.createdAt(),
                Graph.from(problem.graph()));
    }
}
