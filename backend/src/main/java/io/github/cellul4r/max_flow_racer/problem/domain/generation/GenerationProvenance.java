package io.github.cellul4r.max_flow_racer.problem.domain.generation;

import java.util.Optional;
import java.util.OptionalLong;

public record GenerationProvenance(
        long requestedSeed,
        OptionalLong candidateSeed,
        String generatorVersion,
        int attempts,
        Optional<FallbackProvenance> fallback) {
    public GenerationProvenance {
        if (candidateSeed == null || fallback == null) {
            throw new IllegalArgumentException("Generation provenance options must not be null");
        }
        if (generatorVersion == null || generatorVersion.isBlank()) {
            throw new IllegalArgumentException("Generator version must not be null or blank");
        }
        if (attempts < 1 || attempts > GraphGenerator.MAX_ATTEMPTS) {
            throw new IllegalArgumentException("Generation attempts must be between one and sixty-four");
        }
        if (candidateSeed.isPresent() == fallback.isPresent()) {
            throw new IllegalArgumentException("Generation must identify either an accepted candidate or a fallback");
        }
        if (fallback.isPresent() && attempts != GraphGenerator.MAX_ATTEMPTS) {
            throw new IllegalArgumentException("Fallback is used only after all attempts are exhausted");
        }
    }
}
