package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.gameplay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.RoundProblemRow;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.SessionRoundJpaRepository;
import io.github.cellul4r.max_flow_racer.problem.application.gateway.LoadProblemGraphGateway;

/**
 * The adapter's own decisions, with Spring Data and the problem port replaced
 * by mocks: cases a real database cannot reach. Real SQL is covered by
 * JpaRoundProblemAdapterTest.
 */
class JpaRoundProblemAdapterUnitTest {
    private static final long ROUND = 7;
    private static final long PROBLEM = 12;

    private final SessionRoundJpaRepository rounds = mock(SessionRoundJpaRepository.class);
    private final LoadProblemGraphGateway graphs = mock(LoadProblemGraphGateway.class);
    private final JpaRoundProblemAdapter adapter = new JpaRoundProblemAdapter(rounds, graphs);

    /** The foreign key stops this in a real database, so it is a broken database, not "no such round". */
    @Test
    void aRoundWhoseProblemIsMissingFailsLoudly() {
        when(rounds.findProblemAndMode(ROUND)).thenReturn(Optional.of(new RoundProblemRow(PROBLEM, GameMode.GUIDED)));
        when(graphs.findGraph(PROBLEM)).thenReturn(Optional.empty());

        var failure = assertThrows(IllegalStateException.class, () -> adapter.find(ROUND));
        assertEquals("Round 7 points to problem 12, which is missing", failure.getMessage());
    }

    @Test
    void anUnknownRoundNeverAsksForAGraph() {
        when(rounds.findProblemAndMode(ROUND)).thenReturn(Optional.empty());

        assertEquals(Optional.empty(), adapter.find(ROUND));
        verifyNoInteractions(graphs);
    }

    @Test
    void rejectsMissingCollaborators() {
        assertThrows(IllegalArgumentException.class, () -> new JpaRoundProblemAdapter(null, graphs));
        assertThrows(IllegalArgumentException.class, () -> new JpaRoundProblemAdapter(rounds, null));
    }
}
