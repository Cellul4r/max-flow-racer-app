package io.github.cellul4r.max_flow_racer.livesession.application;

import static io.github.cellul4r.max_flow_racer.livesession.application.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.LiveSessionUseCaseFixtures.NOW;
import static io.github.cellul4r.max_flow_racer.livesession.application.LiveSessionUseCaseFixtures.clock;
import static io.github.cellul4r.max_flow_racer.livesession.application.LobbyUseCaseFixtures.PIN;
import static io.github.cellul4r.max_flow_racer.livesession.application.LobbyUseCaseFixtures.launch;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.livesession.domain.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.RoundEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.RoundEnding;
import io.github.cellul4r.max_flow_racer.livesession.domain.SessionState;

/**
 * The last verified finish ends the round, against in-memory sessions; which
 * players have finished is decided by the JPA adapter and tested there.
 */
class EndRoundIfAllFinishedUseCaseTest {
    private static final long ROUND_ID = 77;
    private static final Instant GO = NOW.plusSeconds(5);

    private final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
    private final InMemoryParticipantRepository participants = new InMemoryParticipantRepository(sessions);
    private final InMemoryRoundEndings endings = new InMemoryRoundEndings(sessions);
    private final GameSession game = launch(sessions, PIN);

    @BeforeEach
    void startRoundOne() {
        new JoinSessionUseCase(participants, participants, new ScriptedSeatTokenGenerator(),
                new ScriptedAvatarPicker(), clock()).execute(PIN, "Alex", Optional.empty());
        new StartRoundUseCase(sessions, clock()).execute(HOST, game.id(), 1);
        endings.identify(ROUND_ID, game.id(), 1);
    }

    @Test
    void theLastFinishEndsTheRoundAtTheClockTime() {
        endings.everyoneFinished(ROUND_ID);

        assertTrue(useCaseAt(GO.plusSeconds(90)).execute(ROUND_ID));

        GameSession ended = sessions.byId(game.id()).orElseThrow();
        assertEquals(SessionState.BETWEEN_ROUNDS, ended.state());
        assertEquals(Optional.of(new RoundEnding(GO.plusSeconds(90), RoundEndReason.ALL_FINISHED)),
                ended.rounds().get(0).ending());
    }

    @Test
    void someoneStillRacingKeepsTheRoundRunning() {
        GameSession running = sessions.byId(game.id()).orElseThrow();

        assertFalse(useCaseAt(GO.plusSeconds(90)).execute(ROUND_ID));

        assertEquals(Optional.of(running), sessions.byId(game.id()));
    }

    @Test
    void aRoundThatHasEndedIsNotEndedAgain() {
        endings.everyoneFinished(ROUND_ID);
        useCaseAt(GO.plusSeconds(90)).execute(ROUND_ID);
        GameSession ended = sessions.byId(game.id()).orElseThrow();

        assertFalse(useCaseAt(GO.plusSeconds(91)).execute(ROUND_ID));

        assertEquals(Optional.of(ended), sessions.byId(game.id()));
    }

    @ParameterizedTest
    @ValueSource(longs = { 0, -1 })
    void rejectsAnInvalidRoundId(long invalid) {
        assertThrows(IllegalArgumentException.class, () -> useCaseAt(GO).execute(invalid));
    }

    @Test
    void rejectsMissingDependencies() {
        assertThrows(IllegalArgumentException.class, () -> new EndRoundIfAllFinishedUseCase(null, clock()));
        assertThrows(IllegalArgumentException.class, () -> new EndRoundIfAllFinishedUseCase(endings, null));
    }

    private EndRoundIfAllFinishedUseCase useCaseAt(Instant at) {
        return new EndRoundIfAllFinishedUseCase(endings, Clock.fixed(at, ZoneOffset.UTC));
    }
}
