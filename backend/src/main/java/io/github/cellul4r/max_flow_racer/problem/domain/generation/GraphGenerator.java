package io.github.cellul4r.max_flow_racer.problem.domain.generation;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;

import java.util.Optional;
import java.util.OptionalLong;
import java.util.Random;

public final class GraphGenerator {
    public static final String VERSION = "dag-v1";
    public static final int MAX_ATTEMPTS = 64;

    private final CandidateGraphFactory candidates;
    private final FallbackCatalog fallbacks;
    private final GeneratedGraphValidator validator = new GeneratedGraphValidator();

    public GraphGenerator() {
        this(new SeededDagGenerator(), new PrevalidatedFallbacks());
    }

    GraphGenerator(CandidateGraphFactory candidates, FallbackCatalog fallbacks) {
        if (candidates == null || fallbacks == null) {
            throw new IllegalArgumentException("Generation dependencies must not be null");
        }
        this.candidates = candidates;
        this.fallbacks = fallbacks;
    }

    public GeneratedProblem generate(Difficulty difficulty, long seed) {
        if (difficulty == null) {
            throw new IllegalArgumentException("Difficulty must not be null");
        }
        Random random = new Random(seed);
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            long candidateSeed = random.nextLong();
            FlowNetwork graph = candidates.create(difficulty, candidateSeed);
            Optional<CandidateAssessment> assessment = validator.assess(graph, difficulty);
            if (assessment.isPresent()) {
                return problem(graph, difficulty, assessment.orElseThrow(), new GenerationProvenance(
                        seed, OptionalLong.of(candidateSeed), VERSION, attempt, Optional.empty()));
            }
        }
        FallbackEntry fallback = fallbacks.select(difficulty, seed);
        if (fallback == null || fallback.graph() == null || fallback.provenance() == null) {
            throw new IllegalStateException("Fallback catalog entry is incomplete");
        }
        CandidateAssessment assessment = validator.assess(fallback.graph(), difficulty)
                .orElseThrow(() -> new IllegalStateException("Fallback does not satisfy its difficulty profile"));
        return problem(fallback.graph(), difficulty, assessment, new GenerationProvenance(
                seed, OptionalLong.empty(), VERSION, MAX_ATTEMPTS, Optional.of(fallback.provenance())));
    }

    private GeneratedProblem problem(FlowNetwork graph, Difficulty difficulty,
            CandidateAssessment assessment, GenerationProvenance provenance) {
        return new GeneratedProblem(graph, difficulty, difficulty.settings(), provenance,
                assessment.analysis(), assessment.certificate());
    }
}
