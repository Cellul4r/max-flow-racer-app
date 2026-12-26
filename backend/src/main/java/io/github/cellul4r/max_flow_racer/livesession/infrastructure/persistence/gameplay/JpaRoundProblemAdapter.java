package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.gameplay;

import java.util.Optional;

import org.springframework.transaction.annotation.Transactional;

import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundProblem;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundProblemGateway;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.RoundProblemRow;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.SessionRoundJpaRepository;
import io.github.cellul4r.max_flow_racer.problem.application.gateway.LoadProblemGraphGateway;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;

/**
 * Implements gameplay's round lookup from live-session data: the round says
 * which problem it uses and its game says the mode; the problem module gives
 * the graph through its own port, whoever owns the problem, because players
 * never own it. Live-session depends on gameplay here, never the other way
 * round. One read-only transaction covers both reads.
 *
 * <p>Not component-scanned: {@code LiveSessionConfiguration} registers it as
 * the single {@code RoundProblemGateway} bean, like every adapter in this
 * project.
 */
public class JpaRoundProblemAdapter implements RoundProblemGateway {

    private final SessionRoundJpaRepository rounds;
    private final LoadProblemGraphGateway graphs;

    public JpaRoundProblemAdapter(SessionRoundJpaRepository rounds, LoadProblemGraphGateway graphs) {
        if (rounds == null || graphs == null) {
            throw new IllegalArgumentException("Round repository and graph gateway must not be null");
        }
        this.rounds = rounds;
        this.graphs = graphs;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RoundProblem> find(long roundId) {
        return rounds.findProblemAndMode(roundId).map(row -> new RoundProblem(graphOf(roundId, row), row.mode()));
    }

    /** The foreign key guarantees the problem exists, so a missing one is a broken database, not a player error. */
    private FlowNetwork graphOf(long roundId, RoundProblemRow row) {
        return graphs.findGraph(row.problemId()).orElseThrow(() -> new IllegalStateException(
                "Round " + roundId + " points to problem " + row.problemId() + ", which is missing"));
    }
}
