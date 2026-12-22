package io.github.cellul4r.max_flow_racer.problem.application;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.GraphGenerator;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;

public final class GenerateProblemPreviewUseCase {
    private final GraphGenerator graphGenerator;
    private final ProblemSeedGenerator seedGenerator;

    public GenerateProblemPreviewUseCase(GraphGenerator graphGenerator, ProblemSeedGenerator seedGenerator) {
        if (graphGenerator == null) {
            throw new IllegalArgumentException("Graph generator must not be null");
        }
        if (seedGenerator == null) {
            throw new IllegalArgumentException("Seed generator must not be null");
        }
        this.graphGenerator = graphGenerator;
        this.seedGenerator = seedGenerator;
    }

    public record Result(
            FlowNetwork graph,
            Difficulty difficulty,
            long requestedSeed,
            String generatorVersion) {
    }

    public Result execute(Difficulty difficulty) {
        if (difficulty == null) {
            throw new IllegalArgumentException("Difficulty must not be null");
        }

        long seed = seedGenerator.nextSeed();
        var generatedProblem = graphGenerator.generate(difficulty, seed);
        return new Result(
                generatedProblem.graph(),
                generatedProblem.difficulty(),
                generatedProblem.provenance().requestedSeed(),
                generatedProblem.provenance().generatorVersion());
    }
}
