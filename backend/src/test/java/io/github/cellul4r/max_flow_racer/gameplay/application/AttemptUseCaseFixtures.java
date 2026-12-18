package io.github.cellul4r.max_flow_racer.gameplay.application;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.AttemptKey;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundProblem;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayerAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.ClientActionId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswerChecker;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.ResidualEdit;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.ChallengeMoveValidation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.MoveValidations;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided.GuidedMoveValidation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure.MoveStructureChecker;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;

/**
 * Shared setup for the gameplay use-case tests: one participant's attempt in
 * round {@link #ROUND} (found by {@link #KEY}), a fixed server time, and
 * attempts already played up to a given move. Network: S=1, 2, 3, T=4 from {@code GameplayFixtures}.
 */
final class AttemptUseCaseFixtures {
    static final long PARTICIPANT = 7;
    static final long OTHER_PARTICIPANT = 8;
    static final long ROUND = 15;
    static final long OTHER_ROUND = 16;
    static final AttemptKey KEY = new AttemptKey(ROUND, PARTICIPANT);
    static final Instant NOW = Instant.parse("2026-12-02T10:15:30Z");

    static final MoveValidations VALIDATIONS = new MoveValidations(Map.of(
            GameMode.GUIDED, new GuidedMoveValidation(new MoveStructureChecker()),
            GameMode.CHALLENGE, new ChallengeMoveValidation(new MoveStructureChecker())));

    /** The one final-answer checker; every answer is marked strictly, in either mode. */
    static final FinalAnswerChecker CHECKER = new FinalAnswerChecker(
            new GuidedMoveValidation(new MoveStructureChecker()));
    /** {S} with its leaving edges S->2 and S->3 is a minimum cut; the maximum flow is 5. */
    static final FinalAnswer RIGHT = new FinalAnswer(5, Set.of(S), Set.of(new EdgeId(1), new EdgeId(2)));
    static final FinalAnswer WRONG_FLOW = new FinalAnswer(4, Set.of(S), Set.of(new EdgeId(1), new EdgeId(2)));

    // Well-formed Challenge moves with different typed values, so their snapshots differ.
    static final AugmentationMove A = move(List.of(forward(1), forward(4)), new ResidualEdit(forward(1), 2));
    static final AugmentationMove B = move(List.of(forward(2), forward(5)), new ResidualEdit(forward(2), 1));
    /** S->2->T with backward edge 2->S typed as 99: well-formed, but wrong in Guided Mode. */
    static final AugmentationMove C = move(List.of(forward(1), forward(4)), new ResidualEdit(backward(1), 99));
    static final AugmentationMove D = move(List.of(forward(2), forward(5)), new ResidualEdit(forward(5), 0));

    private AttemptUseCaseFixtures() {
    }

    /** A runner whose round is open and whose clock always reads {@link #NOW}. */
    static AttemptActionRunner runner(InMemoryPlayerAttemptRepository attempts) {
        return runner(attempts, new InMemoryRoundProblems());
    }

    /** The same, starting a player's first attempt from {@code roundProblems}. */
    static AttemptActionRunner runner(InMemoryPlayerAttemptRepository attempts, InMemoryRoundProblems roundProblems) {
        return new AttemptActionRunner(attempts, attempts, roundProblems, new FakeActiveRoundGateway(),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    /** Round {@link #ROUND} on the fixture network in {@code mode}, for a player's first action. */
    static InMemoryRoundProblems roundIn(GameMode mode) {
        return new InMemoryRoundProblems().add(ROUND, new RoundProblem(network(), mode));
    }

    /** A new attempt with {@code moves} already submitted in order, at revision {@code moves.length}. */
    static PlayerAttempt played(GameMode mode, AugmentationMove... moves) {
        PlayerAttempt attempt = PlayerAttempt.start(network(), mode);
        for (AugmentationMove move : moves) {
            attempt.submit(new SubmitAugmentation(newId(), attempt.revision(), attempt.head(), move),
                    VALIDATIONS.forMode(mode));
        }
        return attempt;
    }

    static ClientActionId newId() {
        return new ClientActionId(UUID.randomUUID());
    }

    private static AugmentationMove move(List<ResidualEdgeId> path, ResidualEdit edit) {
        return new AugmentationMove(path, 1, List.of(edit));
    }
}
