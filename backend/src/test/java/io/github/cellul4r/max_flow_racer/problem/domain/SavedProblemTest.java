package io.github.cellul4r.max_flow_racer.problem.domain;

import static io.github.cellul4r.max_flow_racer.problem.domain.SavedProblemFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;

class SavedProblemTest {
    private final FlowNetwork graph = network();

    @ParameterizedTest
    @ValueSource(longs = { Long.MIN_VALUE, -1, 0, 42, Long.MAX_VALUE })
    void keepsEveryFieldAsGivenForAnySignedSeed(long seed) {
        SavedProblem problem = new SavedProblem(15, Difficulty.HARD, seed, GENERATOR_VERSION, CREATED_AT, graph);

        assertAll(
                () -> assertEquals(15, problem.id()),
                () -> assertEquals(Difficulty.HARD, problem.difficulty()),
                () -> assertEquals(seed, problem.requestedSeed()),
                () -> assertEquals(GENERATOR_VERSION, problem.generatorVersion()),
                () -> assertEquals(CREATED_AT, problem.createdAt()),
                () -> assertSame(graph, problem.graph()));
    }

    @ParameterizedTest
    @ValueSource(longs = { 0, -1, Long.MIN_VALUE })
    void rejectsANonPositiveId(long invalidId) {
        assertThrows(IllegalArgumentException.class,
                () -> new SavedProblem(invalidId, Difficulty.EASY, 42, GENERATOR_VERSION, CREATED_AT, graph));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "  ", "\t" })
    void rejectsAMissingOrBlankGeneratorVersion(String generatorVersion) {
        assertThrows(IllegalArgumentException.class,
                () -> new SavedProblem(15, Difficulty.EASY, 42, generatorVersion, CREATED_AT, graph));
    }

    @Test
    void rejectsMissingDifficultyCreationTimeOrGraph() {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new SavedProblem(15, null, 42, GENERATOR_VERSION, CREATED_AT, graph)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new SavedProblem(15, Difficulty.EASY, 42, GENERATOR_VERSION, null, graph)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new SavedProblem(15, Difficulty.EASY, 42, GENERATOR_VERSION, CREATED_AT, null)));
    }
}
