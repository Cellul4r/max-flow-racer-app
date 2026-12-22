package io.github.cellul4r.max_flow_racer.problem.domain.generation.reference;

import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualDirection;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import static io.github.cellul4r.max_flow_racer.problem.domain.generation.GenerationTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class CancellationCertifierTest {
    private final ReferenceFlowAnalyzer analyzer = new ReferenceFlowAnalyzer();
    private final CancellationCertifier certifier = new CancellationCertifier();
    private final FlowNetwork diamond = graph(4, new int[][]{
            {1,2,1}, {1,3,1}, {2,3,1}, {2,4,1}, {3,4,1}});

    @Test
    void certifiesTrapAndShowsCancellationFreeAlternative() {
        ReferenceAnalysis reference = analyzer.analyze(diamond);
        CancellationCertificate certificate = certifier.find(diamond, reference).orElseThrow();
        assertEquals(2, reference.maxFlow());
        assertFalse(reference.usesBackwardEdges());
        assertEquals(List.of(new ReferenceAugmentation(List.of(forward(1), forward(3), forward(5)), 1)),
                certificate.prefix());
        assertEquals(1, certificate.flowAfterPrefix());
        assertTrue(certifier.isValid(diamond, certificate, minimumCut(diamond)));
        assertEquals(1, replay(diamond, certificate.prefix()).flow());
        ResidualState state = analyzer.replay(diamond, certificate.prefix());
        assertTrue(state.next(true).isEmpty());
        ReferenceAugmentation continuation = state.next(false).orElseThrow();
        assertTrue(continuation.path().stream().anyMatch(id -> id.direction() == ResidualDirection.BACKWARD));
        state.apply(continuation);
        assertEquals(2, state.flow());
    }

    @Test
    void rejectsPrefixesThatAreMalformedPartialAlreadyOptimalOrNotBlocked() {
        ReferenceAugmentation optimalFirst = new ReferenceAugmentation(List.of(forward(1), forward(4)), 1);
        CancellationCertificate notBlocked = new CancellationCertificate(List.of(optimalFirst), 1);
        assertFalse(certifier.isValid(diamond, notBlocked, 2));
        assertFalse(certifier.isValid(null, notBlocked, 2));
        assertFalse(certifier.isValid(diamond, null, 2));
        assertFalse(certifier.isValid(diamond, notBlocked, 1));
        CancellationCertificate unknown = new CancellationCertificate(
                List.of(new ReferenceAugmentation(List.of(forward(99)), 1)), 1);
        assertFalse(certifier.isValid(diamond, unknown, 2));
        FlowNetwork larger = graph(4, new int[][]{
                {1,2,3}, {1,3,3}, {2,3,3}, {2,4,3}, {3,4,3}});
        CancellationCertificate partial = new CancellationCertificate(
                List.of(new ReferenceAugmentation(List.of(forward(1), forward(3), forward(5)), 1)), 1);
        assertFalse(certifier.isValid(larger, partial, 6));
        var badThenBackward = new CancellationCertificate(List.of(
                new ReferenceAugmentation(List.of(forward(1), forward(3), forward(5)), 1),
                new ReferenceAugmentation(List.of(forward(2),
                        new ResidualEdgeId(new EdgeId(3), ResidualDirection.BACKWARD), forward(4)), 1)), 2);
        assertFalse(certifier.isValid(diamond, badThenBackward, 3));
    }

    @Test
    void missingMotifOrBypassedTrapDoesNotProduceCertificate() {
        FlowNetwork tiny = graph(2, new int[][]{{1,2,1}});
        assertTrue(certifier.find(tiny, analyzer.analyze(tiny)).isEmpty());
        FlowNetwork missing = graph(4, new int[][]{{1,2,1}, {2,4,1}, {1,3,1}, {3,4,1}});
        assertTrue(certifier.find(missing, analyzer.analyze(missing)).isEmpty());
        FlowNetwork chain = graph(4, new int[][]{{1,2,1}, {2,3,1}, {3,4,1}});
        assertTrue(certifier.find(chain, analyzer.analyze(chain)).isEmpty());
    }

    @Test
    void certificatesValidateAndCopyTheirPrefix() {
        ReferenceAugmentation step = new ReferenceAugmentation(List.of(forward(1)), 1);
        List<ReferenceAugmentation> mutable = new ArrayList<>(List.of(step));
        CancellationCertificate certificate = new CancellationCertificate(mutable, 1);
        mutable.clear();
        assertEquals(List.of(step), certificate.prefix());
        assertThrows(UnsupportedOperationException.class, () -> certificate.prefix().clear());
        assertThrows(IllegalArgumentException.class, () -> new CancellationCertificate(null, 1));
        assertThrows(IllegalArgumentException.class, () -> new CancellationCertificate(List.of(), 1));
        assertThrows(IllegalArgumentException.class,
                () -> new CancellationCertificate(Arrays.asList((ReferenceAugmentation) null), 1));
        assertThrows(IllegalArgumentException.class, () -> new CancellationCertificate(List.of(step), 0));
        assertThrows(IllegalArgumentException.class, () -> new CancellationCertificate(List.of(step), 2));
    }
}
