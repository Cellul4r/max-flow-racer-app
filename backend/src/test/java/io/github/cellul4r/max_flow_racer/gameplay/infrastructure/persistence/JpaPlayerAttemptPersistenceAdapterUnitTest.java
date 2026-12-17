package io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.network;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayedAttempts.A;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayedAttempts.submitAll;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.AttemptKey;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundDoorGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundProblemGateway;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayerAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.repository.AttemptCommandJpaRepository;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.repository.AugmentationStepJpaRepository;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.repository.PlayerAttemptJpaRepository;

/**
 * Calls the adapter refuses before touching the database, with Spring Data
 * replaced by mocks. Real SQL is covered by JpaPlayerAttemptPersistenceAdapterTest.
 */
class JpaPlayerAttemptPersistenceAdapterUnitTest {
    private static final AttemptKey KEY = new AttemptKey(7, 4);

    private final PlayerAttemptJpaRepository attempts = mock(PlayerAttemptJpaRepository.class);
    private final AugmentationStepJpaRepository steps = mock(AugmentationStepJpaRepository.class);
    private final AttemptCommandJpaRepository commands = mock(AttemptCommandJpaRepository.class);
    private final RoundProblemGateway roundProblems = mock(RoundProblemGateway.class);
    private final RoundDoorGateway roundDoor = mock(RoundDoorGateway.class);
    private final Clock clock = Clock.systemUTC();
    private final JpaPlayerAttemptPersistenceAdapter adapter = new JpaPlayerAttemptPersistenceAdapter(attempts, steps,
            commands, roundProblems, roundDoor, clock);

    /** A save always has something new: the runner saves only when an action moved the revision. */
    @Test
    void refusesASaveWithNothingNewToSave() {
        PlayerAttempt atRevisionOne = PlayerAttempt.start(network(), GameMode.CHALLENGE);
        submitAll(atRevisionOne, A);

        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> adapter.saveIfRevisionMatches(KEY, 1, atRevisionOne)),
                () -> assertThrows(IllegalArgumentException.class, () -> adapter.saveIfRevisionMatches(KEY, 2, atRevisionOne)),
                () -> assertThrows(IllegalArgumentException.class, () -> adapter.saveIfRevisionMatches(KEY, -1, atRevisionOne)));
        verifyNoInteractions(attempts, steps, commands, roundDoor);
    }

    @Test
    void refusesMissingArguments() {
        PlayerAttempt attempt = PlayerAttempt.start(network(), GameMode.CHALLENGE);
        submitAll(attempt, A);

        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> adapter.findByKey(null)),
                () -> assertThrows(IllegalArgumentException.class, () -> adapter.saveIfRevisionMatches(null, 0, attempt)),
                () -> assertThrows(IllegalArgumentException.class, () -> adapter.saveIfRevisionMatches(KEY, 0, null)));
        verifyNoInteractions(attempts, steps, commands, roundDoor);
    }

    @Test
    void refusesMissingCollaborators() {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new JpaPlayerAttemptPersistenceAdapter(null, steps, commands, roundProblems, roundDoor,
                                clock)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new JpaPlayerAttemptPersistenceAdapter(attempts, null, commands, roundProblems,
                                roundDoor, clock)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new JpaPlayerAttemptPersistenceAdapter(attempts, steps, null, roundProblems, roundDoor,
                                clock)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new JpaPlayerAttemptPersistenceAdapter(attempts, steps, commands, null, roundDoor,
                                clock)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new JpaPlayerAttemptPersistenceAdapter(attempts, steps, commands, roundProblems, null,
                                clock)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new JpaPlayerAttemptPersistenceAdapter(attempts, steps, commands, roundProblems,
                                roundDoor, null)));
    }
}
