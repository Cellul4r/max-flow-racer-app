package io.github.cellul4r.max_flow_racer.problem.domain.generation.settings;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GenerationSettingsTest {

    @Test
    void presetsMatchApprovedTable() {
        assertEquals(new GenerationSettings(5, 6, 1, 9, 2, 3,
                CancellationPolicy.REFERENCE_FORWARD_ONLY), Difficulty.EASY.settings());
        assertEquals(new GenerationSettings(7, 10, 1, 15, 3, 5,
                CancellationPolicy.OPTIONAL), Difficulty.MEDIUM.settings());
        assertEquals(new GenerationSettings(9, 15, 1, 20, 4, 6,
                CancellationPolicy.CERTIFIED_TRAP), Difficulty.HARD.settings());
    }

    @ParameterizedTest
    @CsvSource({"2,1,1,9,1,2", "5,3,1,9,1,2", "5,10,1,9,1,2",
            "5,6,0,9,1,2", "5,6,-1,9,1,2", "5,6,10,9,1,2",
            "5,6,1,9,0,2", "5,6,1,9,3,2"})
    void rejectsInvalidBounds(int nodes, int edges, int min, int max, int minMoves, int maxMoves) {
        assertThrows(IllegalArgumentException.class, () -> new GenerationSettings(
                nodes, edges, min, max, minMoves, maxMoves, CancellationPolicy.OPTIONAL));
    }

    @Test
    void rejectsNullPolicy() {
        assertThrows(IllegalArgumentException.class,
                () -> new GenerationSettings(5, 6, 1, 9, 2, 3, null));
    }

    @Test
    void acceptsInclusiveFeasibilityAndNumericBoundaries() {
        assertEquals(4, new GenerationSettings(5, 4, 1, 1, 1, 1,
                CancellationPolicy.OPTIONAL).edgeCount());
        assertEquals(9, new GenerationSettings(5, 9, 1, Integer.MAX_VALUE, 1, 2,
                CancellationPolicy.OPTIONAL).edgeCount());
        assertEquals(99_999, new GenerationSettings(100_000, 99_999, 1, 9, 1, 2,
                CancellationPolicy.OPTIONAL).edgeCount());
    }
}
