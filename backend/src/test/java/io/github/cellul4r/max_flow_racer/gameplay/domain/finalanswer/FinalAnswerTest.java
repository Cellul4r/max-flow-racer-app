package io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;

class FinalAnswerTest {
    @Test
    void keepsAnIndependentCopyOfTheSets() {
        Set<NodeId> side = new HashSet<>(Set.of(S));
        Set<EdgeId> edges = new HashSet<>(Set.of(new EdgeId(1)));
        FinalAnswer answer = new FinalAnswer(5, side, edges);

        side.add(TWO);
        edges.add(new EdgeId(2));

        assertEquals(Set.of(S), answer.sourceSide());
        assertEquals(Set.of(new EdgeId(1)), answer.cutEdges());
        assertThrows(UnsupportedOperationException.class, () -> answer.sourceSide().add(T));
    }

    @Test
    void answersWithTheSameValuesAreEqualSoARetryIsRecognised() {
        assertEquals(new FinalAnswer(5, Set.of(S, TWO), Set.of(new EdgeId(2))),
                new FinalAnswer(5, Set.of(TWO, S), Set.of(new EdgeId(2))));
    }

    @Test
    void rejectsMissingParts() {
        Set<NodeId> withNull = new HashSet<>(Arrays.asList(S, null));
        Set<EdgeId> edgesWithNull = new HashSet<>(Arrays.asList(new EdgeId(1), null));

        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> new FinalAnswer(5, null, Set.of())),
                () -> assertThrows(IllegalArgumentException.class, () -> new FinalAnswer(5, Set.of(S), null)),
                () -> assertThrows(IllegalArgumentException.class, () -> new FinalAnswer(5, withNull, Set.of())),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new FinalAnswer(5, Set.of(S), edgesWithNull)));
    }
}
