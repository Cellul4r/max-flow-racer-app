package io.github.cellul4r.max_flow_racer.problem.domain.generation;

import java.util.Optional;
import java.util.OptionalLong;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;

import static org.junit.jupiter.api.Assertions.*;

class GeneratedProblemTest {
    private final GraphGenerator generator = new GraphGenerator();

    @Test
    void resultCollectionsAreImmutable() {
        GeneratedProblem result = generator.generate(Difficulty.HARD, 0);
        assertThrows(UnsupportedOperationException.class, () -> result.graph().nodes().clear());
        assertThrows(UnsupportedOperationException.class, () -> result.graph().edges().clear());
        assertThrows(UnsupportedOperationException.class, () -> result.referenceAnalysis().augmentations().clear());
        assertThrows(UnsupportedOperationException.class,
                () -> result.referenceAnalysis().augmentations().getFirst().path().clear());
        assertThrows(UnsupportedOperationException.class,
                () -> result.cancellationCertificate().orElseThrow().prefix().clear());
    }

    @Test
    void validatesGenerationAndFallbackProvenance() {
        var fallback = Optional.of(new FallbackProvenance(1, 0, -1));
        assertThrows(IllegalArgumentException.class, () -> new FallbackProvenance(0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new FallbackProvenance(4, 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> new GenerationProvenance(0, null, "dag-v1", 1, Optional.empty()));
        assertThrows(IllegalArgumentException.class,
                () -> new GenerationProvenance(0, OptionalLong.of(1), "dag-v1", 1, null));
        for (String version : new String[]{null, "", "   "}) {
            assertThrows(IllegalArgumentException.class,
                    () -> new GenerationProvenance(0, OptionalLong.of(1), version, 1, Optional.empty()));
        }
        for (int attempts : new int[]{0, 65}) {
            assertThrows(IllegalArgumentException.class,
                    () -> new GenerationProvenance(0, OptionalLong.of(1), "dag-v1", attempts, Optional.empty()));
        }
        assertThrows(IllegalArgumentException.class,
                () -> new GenerationProvenance(0, OptionalLong.empty(), "dag-v1", 1, Optional.empty()));
        assertThrows(IllegalArgumentException.class,
                () -> new GenerationProvenance(0, OptionalLong.of(1), "dag-v1", 64, fallback));
        assertThrows(IllegalArgumentException.class,
                () -> new GenerationProvenance(0, OptionalLong.empty(), "dag-v1", 63, fallback));
    }

    @Test
    void rejectsIncompleteOrContradictoryGeneratedResults() {
        GeneratedProblem easy = generator.generate(Difficulty.EASY, 0);
        assertThrows(IllegalArgumentException.class, () -> new GeneratedProblem(null, easy.difficulty(),
                easy.settings(), easy.provenance(), easy.referenceAnalysis(), Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> new GeneratedProblem(easy.graph(), null,
                easy.settings(), easy.provenance(), easy.referenceAnalysis(), Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> new GeneratedProblem(easy.graph(), easy.difficulty(),
                null, easy.provenance(), easy.referenceAnalysis(), Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> new GeneratedProblem(easy.graph(), easy.difficulty(),
                easy.settings(), null, easy.referenceAnalysis(), Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> new GeneratedProblem(easy.graph(), easy.difficulty(),
                easy.settings(), easy.provenance(), null, Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> new GeneratedProblem(easy.graph(), easy.difficulty(),
                easy.settings(), easy.provenance(), easy.referenceAnalysis(), null));
        assertThrows(IllegalArgumentException.class, () -> new GeneratedProblem(easy.graph(), easy.difficulty(),
                Difficulty.HARD.settings(), easy.provenance(), easy.referenceAnalysis(), Optional.empty()));
        GeneratedProblem hard = generator.generate(Difficulty.HARD, 0);
        assertThrows(IllegalArgumentException.class, () -> new GeneratedProblem(hard.graph(), hard.difficulty(),
                hard.settings(), hard.provenance(), hard.referenceAnalysis(), Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> new GeneratedProblem(easy.graph(), easy.difficulty(),
                easy.settings(), easy.provenance(), easy.referenceAnalysis(), hard.cancellationCertificate()));
    }
}
