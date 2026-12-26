package io.github.cellul4r.max_flow_racer.problem.domain.generation;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.reference.ReferenceAnalysis;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.GenerationSettings;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.Edge;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualDirection;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static io.github.cellul4r.max_flow_racer.problem.domain.generation.GenerationTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class GraphGeneratorTest {
    private final PrevalidatedFallbacks catalog = new PrevalidatedFallbacks();

    @ParameterizedTest
    @EnumSource(Difficulty.class)
    void seedSweepVerifiesProfilesIndependentCutsTracesAndCertificates(Difficulty difficulty) {
        GraphGenerator generator = new GraphGenerator();
        var variation = new HashSet<FlowNetwork>();
        for (long seed = 0; seed < 256; seed++) {
            GeneratedProblem problem = generator.generate(difficulty, seed);
            assertEquals(problem, generator.generate(difficulty, seed));
            variation.add(problem.graph());
            assertEquals(difficulty, problem.difficulty());
            assertEquals(difficulty.settings(), problem.settings());
            assertEquals(seed, problem.provenance().requestedSeed());
            assertEquals("dag-v1", problem.provenance().generatorVersion());
            assertTrue(problem.provenance().attempts() >= 1 && problem.provenance().attempts() <= 64);
            verifyProblem(problem);
        }
        assertTrue(variation.size() > 1);
    }

    @ParameterizedTest
    @EnumSource(Difficulty.class)
    void acceptsExtremeSeedsAndMatchesFrozenVersionedFixtures(Difficulty difficulty) {
        GraphGenerator generator = new GraphGenerator();
        for (long seed : new long[]{-1, Long.MIN_VALUE, Long.MAX_VALUE}) {
            GeneratedProblem problem = generator.generate(difficulty, seed);
            verifyProblem(problem);
            generator.generate(Difficulty.HARD, 42);
            assertEquals(problem, generator.generate(difficulty, seed));
        }
        for (long seed = 0; seed < 3; seed++) {
            FallbackEntry fixture = catalog.select(difficulty, seed);
            GeneratedProblem generated = generator.generate(difficulty, fixture.provenance().requestedSeed());
            assertEquals(fixture.graph(), generated.graph());
            assertEquals(OptionalLong.of(fixture.provenance().candidateSeed()), generated.provenance().candidateSeed());
            assertTrue(generated.provenance().fallback().isEmpty());
        }
    }

    @Test
    void rejectsThenSucceedsWithExactAttemptAndCandidateSeedProvenance() {
        List<Long> received = new ArrayList<>();
        FlowNetwork valid = catalog.select(Difficulty.EASY, 0).graph();
        GraphGenerator generator = new GraphGenerator((difficulty, seed) -> {
            received.add(seed);
            return received.size() < 4 ? graph(3, new int[][]{}) : valid;
        }, (difficulty, seed) -> { throw new AssertionError("Fallback must not be used"); });
        GeneratedProblem problem = generator.generate(Difficulty.EASY, 42);
        Random expected = new Random(42);
        for (long candidateSeed : received) assertEquals(expected.nextLong(), candidateSeed);
        assertEquals(4, problem.provenance().attempts());
        assertEquals(received.getLast().longValue(), problem.provenance().candidateSeed().orElseThrow());
        assertTrue(problem.provenance().fallback().isEmpty());
        verifyProblem(problem);
    }

    @Test
    void acceptsLastAttemptWithoutFallingBack() {
        AtomicInteger calls = new AtomicInteger();
        GraphGenerator generator = new GraphGenerator((difficulty, seed) ->
                calls.incrementAndGet() == 64 ? catalog.select(difficulty, 0).graph() : null,
                (difficulty, seed) -> { throw new AssertionError("Fallback must not be used"); });
        assertEquals(64, generator.generate(Difficulty.EASY, 0).provenance().attempts());
        assertEquals(64, calls.get());
    }

    @ParameterizedTest
    @EnumSource(Difficulty.class)
    void exhaustedCandidatesSelectAndValidateDeterministicFallback(Difficulty difficulty) {
        for (long seed : new long[]{0, 1, 2, -1, Long.MIN_VALUE, Long.MAX_VALUE}) {
            AtomicInteger calls = new AtomicInteger();
            GraphGenerator generator = new GraphGenerator((level, candidateSeed) -> {
                calls.incrementAndGet();
                return graph(3, new int[][]{});
            }, catalog);
            GeneratedProblem problem = generator.generate(difficulty, seed);
            assertEquals(64, calls.get());
            assertEquals(64, problem.provenance().attempts());
            assertTrue(problem.provenance().candidateSeed().isEmpty());
            FallbackProvenance provenance = problem.provenance().fallback().orElseThrow();
            assertEquals(1 + Math.floorMod(seed, 3L), provenance.ordinal());
            assertEquals(catalog.select(difficulty, seed).graph(), problem.graph());
            assertEquals(problem.graph(), new SeededDagGenerator().create(difficulty, provenance.candidateSeed()));
            verifyProblem(problem);
        }
    }

    @Test
    void neverReturnsMissingOrUnsuitableFallback() {
        CandidateGraphFactory rejectAll = (difficulty, seed) -> null;
        assertThrows(IllegalStateException.class,
                () -> new GraphGenerator(rejectAll, (difficulty, seed) -> null).generate(Difficulty.HARD, 0));
        assertThrows(IllegalStateException.class,
                () -> new GraphGenerator(rejectAll, (difficulty, seed) -> new FallbackEntry(
                        new FallbackProvenance(1, 0, 1), null)).generate(Difficulty.HARD, 0));
        assertThrows(IllegalStateException.class,
                () -> new GraphGenerator(rejectAll, (difficulty, seed) -> new FallbackEntry(
                        null, graph(3, new int[][]{}))).generate(Difficulty.HARD, 0));
        assertThrows(IllegalStateException.class,
                () -> new GraphGenerator(rejectAll, (difficulty, seed) -> catalog.select(Difficulty.EASY, seed))
                        .generate(Difficulty.HARD, 0));
    }

    @Test
    void rejectsNullDifficultyAndDependencies() {
        assertThrows(IllegalArgumentException.class, () -> new GraphGenerator().generate(null, 0));
        assertThrows(IllegalArgumentException.class, () -> new GraphGenerator(null, catalog));
        assertThrows(IllegalArgumentException.class, () -> new GraphGenerator(new SeededDagGenerator(), null));
        assertThrows(IllegalArgumentException.class, () -> catalog.select(null, 0));
    }

    private void verifyProblem(GeneratedProblem problem) {
        FlowNetwork graph = problem.graph();
        GenerationSettings settings = problem.settings();
        assertEquals(settings.nodeCount(), graph.nodes().size());
        assertEquals(settings.edgeCount(), graph.edges().size());
        assertEquals(new NodeId(1), graph.source());
        assertEquals(new NodeId(settings.nodeCount()), graph.sink());
        for (int i = 0; i < graph.nodes().size(); i++) assertEquals(new NodeId(i + 1L), graph.nodes().get(i));
        for (int i = 0; i < graph.edges().size(); i++) {
            Edge edge = graph.edges().get(i);
            assertEquals(new EdgeId(i + 1L), edge.id());
            assertTrue(edge.from().value() < edge.to().value());
            assertTrue(edge.capacity() >= settings.minCapacity() && edge.capacity() <= settings.maxCapacity());
            assertFalse(edge.from().equals(graph.source()) && edge.to().equals(graph.sink()));
        }
        for (long i = 1; i < settings.nodeCount(); i++) {
            NodeId from = new NodeId(i);
            NodeId to = new NodeId(i + 1);
            assertTrue(graph.edges().stream().anyMatch(edge -> edge.from().equals(from) && edge.to().equals(to)));
        }
        ReferenceAnalysis reference = problem.referenceAnalysis();
        assertEquals(minimumCut(graph), reference.maxFlow());
        assertEquals(reference.maxFlow(), replay(graph, reference.augmentations()).flow());
        assertTrue(reference.augmentationCount() >= settings.minAugmentations());
        assertTrue(reference.augmentationCount() <= settings.maxAugmentations());
        if (problem.difficulty() == Difficulty.EASY) assertFalse(reference.usesBackwardEdges());
        assertEquals(problem.difficulty() == Difficulty.HARD, problem.cancellationCertificate().isPresent());
        problem.cancellationCertificate().ifPresent(certificate -> {
            Replay prefix = replay(graph, certificate.prefix());
            assertEquals(certificate.flowAfterPrefix(), prefix.flow());
            assertTrue(prefix.flow() < reference.maxFlow());
            assertTrue(certificate.prefix().stream().flatMap(step -> step.path().stream())
                    .allMatch(id -> id.direction() == ResidualDirection.FORWARD));
            var reachable = new HashSet<>(List.of(graph.source()));
            boolean changed;
            do {
                changed = false;
                for (Edge edge : graph.edges()) {
                    if (reachable.contains(edge.from()) && prefix.flows().get(edge.id()) < edge.capacity()) {
                        changed |= reachable.add(edge.to());
                    }
                }
            } while (changed);
            assertFalse(reachable.contains(graph.sink()), "Trap still has a forward-only augmenting path");
        });
    }
}
