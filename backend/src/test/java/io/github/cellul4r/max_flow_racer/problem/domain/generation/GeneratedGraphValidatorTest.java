package io.github.cellul4r.max_flow_racer.problem.domain.generation;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.reference.CancellationCertifier;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.reference.ReferenceAnalysis;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.reference.ReferenceAugmentation;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.CancellationPolicy;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.GenerationSettings;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualDirection;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;

import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static io.github.cellul4r.max_flow_racer.problem.domain.generation.GenerationTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class GeneratedGraphValidatorTest {
    private final GeneratedGraphValidator validator = new GeneratedGraphValidator();

    @Test
    void rejectsUnsuitableStructuresWithoutChangingGeneralGraphRules() {
        GenerationSettings settings = Difficulty.EASY.settings();
        assertFalse(validator.hasValidStructure(null, settings));
        assertFalse(validator.hasValidStructure(graph(3, new int[][]{}), settings));
        assertFalse(validator.hasValidStructure(graph(5, new int[][]{}), settings));
        assertFalse(validator.hasValidStructure(graph(5, new int[][]{
                {1,2,1}, {2,3,1}, {3,4,1}, {4,5,1}, {1,5,1}, {1,3,1}}), settings));
        assertFalse(validator.hasValidStructure(graph(5, new int[][]{
                {1,2,10}, {2,3,1}, {3,4,1}, {4,5,1}, {1,3,1}, {2,4,1}}), settings));
        assertFalse(validator.hasValidStructure(graph(5, new int[][]{
                {1,2,1}, {2,3,1}, {3,2,1}, {3,4,1}, {4,5,1}, {1,4,1}}), settings));
        assertFalse(validator.hasValidStructure(graph(5, new int[][]{
                {1,2,1}, {2,5,1}, {1,3,1}, {3,5,1}, {2,3,1}, {4,5,1}}), settings));
        assertFalse(validator.hasValidStructure(graph(5, new int[][]{
                {1,2,1}, {2,5,1}, {1,3,1}, {3,5,1}, {2,3,1}, {1,4,1}}), settings));
        GenerationSettings minimumTwo = new GenerationSettings(5, 6, 2, 9, 2, 3, CancellationPolicy.OPTIONAL);
        assertFalse(validator.hasValidStructure(graph(5, new int[][]{
                {1,2,1}, {2,3,2}, {3,4,2}, {4,5,2}, {1,3,2}, {2,4,2}}), minimumTwo));
        assertTrue(validator.assess(null, Difficulty.EASY).isEmpty());
        assertTrue(validator.assess(graph(5, new int[][]{}), null).isEmpty());
    }

    @Test
    void enforcesInclusiveCountAndReferenceCancellationPolicies() {
        GenerationSettings settings = Difficulty.EASY.settings();
        assertFalse(validator.acceptsAnalysis(settings, analysis(1, false)));
        assertTrue(validator.acceptsAnalysis(settings, analysis(2, false)));
        assertTrue(validator.acceptsAnalysis(settings, analysis(3, false)));
        assertFalse(validator.acceptsAnalysis(settings, analysis(4, false)));
        assertFalse(validator.acceptsAnalysis(settings, analysis(2, true)));
        assertTrue(validator.acceptsAnalysis(Difficulty.MEDIUM.settings(), analysis(3, true)));
    }

    @ParameterizedTest
    @EnumSource(Difficulty.class)
    void acceptsCandidatesOnlyWithRequiredAnalysisAndCertificates(Difficulty difficulty) {
        SeededDagGenerator candidates = new SeededDagGenerator();
        boolean accepted = false;
        boolean rejected = false;
        for (long seed = 0; seed < 128; seed++) {
            FlowNetwork graph = candidates.create(difficulty, seed);
            var result = validator.assess(graph, difficulty);
            if (result.isPresent()) {
                accepted = true;
                CandidateAssessment assessment = result.orElseThrow();
                assertEquals(minimumCut(graph), assessment.analysis().maxFlow());
                assertEquals(difficulty == Difficulty.HARD, assessment.certificate().isPresent());
                assessment.certificate().ifPresent(certificate -> assertTrue(
                        new CancellationCertifier().isValid(graph, certificate, assessment.analysis().maxFlow())));
            } else {
                rejected = true;
            }
        }
        assertTrue(accepted);
        assertTrue(rejected);
    }

    private ReferenceAnalysis analysis(int count, boolean backward) {
        var steps = IntStream.range(0, count).mapToObj(index -> new ReferenceAugmentation(
                List.of(new ResidualEdgeId(new EdgeId(1), backward
                        ? ResidualDirection.BACKWARD : ResidualDirection.FORWARD)), 1)).toList();
        return new ReferenceAnalysis(count, steps);
    }
}
