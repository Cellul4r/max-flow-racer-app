package io.github.cellul4r.max_flow_racer.problem.domain.generation;

public record FallbackProvenance(int ordinal, long requestedSeed, long candidateSeed) {
    public FallbackProvenance {
        if (ordinal < 1 || ordinal > 3) {
            throw new IllegalArgumentException("Fallback ordinal must be between one and three");
        }
    }
}
