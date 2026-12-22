package io.github.cellul4r.max_flow_racer.problem.dto;

import java.util.List;

import io.github.cellul4r.max_flow_racer.problem.application.GenerateProblemPreviewUseCase;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.Edge;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;
import jakarta.validation.Validation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GenerateProblemPreviewDtoTest {

    @Test
    void mapsAllFieldsAndPreservesGraphOrderWithLabelsBasedOnRoles() {
        NodeId middle = new NodeId(20);
        NodeId sink = new NodeId(7);
        NodeId source = new NodeId(90);
        NodeId last = new NodeId(Long.MAX_VALUE);
        FlowNetwork graph = new FlowNetwork(List.of(middle, sink, source, last), List.of(
                new Edge(new EdgeId(30), last, sink, Integer.MAX_VALUE),
                new Edge(new EdgeId(10), source, middle, 9),
                new Edge(new EdgeId(20), middle, last, 3)), new NodeId(90), new NodeId(7));
        var result = new GenerateProblemPreviewUseCase.Result(graph, Difficulty.MEDIUM, -42, "test-v2");

        GenerateProblemPreviewResponse response = GenerateProblemPreviewResponse.from(result);

        assertAll(
                () -> assertEquals(Difficulty.MEDIUM, response.difficulty()),
                () -> assertEquals("-42", response.requestedSeed()),
                () -> assertEquals("test-v2", response.generatorVersion()),
                () -> assertEquals(90, response.graph().source()),
                () -> assertEquals(7, response.graph().sink()),
                () -> assertEquals(List.of(
                        new GenerateProblemPreviewResponse.Node(20, "20"),
                        new GenerateProblemPreviewResponse.Node(7, "T"),
                        new GenerateProblemPreviewResponse.Node(90, "S"),
                        new GenerateProblemPreviewResponse.Node(Long.MAX_VALUE, Long.toString(Long.MAX_VALUE))),
                        response.graph().nodes()),
                () -> assertEquals(List.of(
                        new GenerateProblemPreviewResponse.Edge(30, Long.MAX_VALUE, 7, Integer.MAX_VALUE),
                        new GenerateProblemPreviewResponse.Edge(10, 90, 20, 9),
                        new GenerateProblemPreviewResponse.Edge(20, 20, Long.MAX_VALUE, 3)), response.graph().edges()));
    }

    @ParameterizedTest
    @ValueSource(longs = {Long.MIN_VALUE, -1, 0, Long.MAX_VALUE})
    void preservesTheEntireSeedValueAsDecimalText(long seed) {
        var result = new GenerateProblemPreviewUseCase.Result(simpleGraph(), Difficulty.EASY, seed, "dag-v1");

        GenerateProblemPreviewResponse response = GenerateProblemPreviewResponse.from(result);

        assertEquals(Long.toString(seed), response.requestedSeed());
    }

    @Test
    void mapsEmptyEdgeLists() {
        NodeId source = new NodeId(1);
        NodeId sink = new NodeId(2);
        FlowNetwork graph = new FlowNetwork(List.of(source, sink), List.of(), source, sink);

        var response = GenerateProblemPreviewResponse.from(
                new GenerateProblemPreviewUseCase.Result(graph, Difficulty.EASY, 42, "dag-v1"));

        assertTrue(response.graph().edges().isEmpty());
        assertEquals(List.of(new GenerateProblemPreviewResponse.Node(1, "S"),
                new GenerateProblemPreviewResponse.Node(2, "T")), response.graph().nodes());
    }

    @Test
    void mappingProducesUnmodifiableNodeAndEdgeLists() {
        var response = GenerateProblemPreviewResponse.from(
                new GenerateProblemPreviewUseCase.Result(simpleGraph(), Difficulty.EASY, 42, "dag-v1"));

        assertAll(
                () -> assertThrows(UnsupportedOperationException.class, () -> response.graph().nodes().clear()),
                () -> assertThrows(UnsupportedOperationException.class, () -> response.graph().edges().clear()));
    }

    @Test
    void requestValidationRequiresDifficultyAndAcceptsEveryPreset() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            for (Difficulty difficulty : Difficulty.values()) {
                assertTrue(validator.validate(new GenerateProblemPreviewRequest(difficulty)).isEmpty());
            }
            var violations = validator.validate(new GenerateProblemPreviewRequest(null));
            assertEquals(1, violations.size());
            assertEquals("difficulty", violations.iterator().next().getPropertyPath().toString());
        }
    }

    private FlowNetwork simpleGraph() {
        NodeId source = new NodeId(1);
        NodeId sink = new NodeId(2);
        return new FlowNetwork(List.of(source, sink),
                List.of(new Edge(new EdgeId(1), source, sink, 5)), source, sink);
    }
}
