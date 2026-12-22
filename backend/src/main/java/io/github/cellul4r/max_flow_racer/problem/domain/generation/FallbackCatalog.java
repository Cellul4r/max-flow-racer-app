package io.github.cellul4r.max_flow_racer.problem.domain.generation;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;

@FunctionalInterface
interface FallbackCatalog {
    FallbackEntry select(Difficulty difficulty, long requestedSeed);
}
