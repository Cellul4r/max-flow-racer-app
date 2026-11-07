package io.github.cellul4r.max_flow_racer.problem.domain.generation;

@FunctionalInterface
interface FallbackCatalog {
    FallbackEntry select(Difficulty difficulty, long requestedSeed);
}
