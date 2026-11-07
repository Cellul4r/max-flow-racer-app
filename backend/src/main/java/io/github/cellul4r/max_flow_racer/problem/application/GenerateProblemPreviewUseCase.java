package io.github.cellul4r.max_flow_racer.problem.application;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GraphGenerator;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;

public final class GenerateProblemPreviewUseCase {
    private final GraphGenerator graphGenerator;

    public GenerateProblemPreviewUseCase(GraphGenerator graphGenerator) {
        if (graphGenerator == null) {
            throw new IllegalArgumentException("Graph generator must not be null");
        }
        this.graphGenerator = graphGenerator;
    }

    public record Result(
            FlowNetwork graph,
            Difficulty difficulty,
            long requestedSeed,
            String generatorVersion) {
    }

    public Result execute(Difficulty difficulty, long seed) {
        if (difficulty == null) {
            throw new IllegalArgumentException("Difficulty must not be null");
        }

        var generatedProblem = graphGenerator.generate(difficulty, seed);
        return new Result(
                generatedProblem.graph(),
                generatedProblem.difficulty(),
                generatedProblem.provenance().requestedSeed(),
                generatedProblem.provenance().generatorVersion());
    }
}
