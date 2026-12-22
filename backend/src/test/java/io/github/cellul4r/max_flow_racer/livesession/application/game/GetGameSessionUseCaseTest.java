package io.github.cellul4r.max_flow_racer.livesession.application.game;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.livesession.application.error.game.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.InvalidSessionRequestException;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryGameSessionRepository;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.NewGameSession;

/** Only the session's host can read it; anyone else sees it as missing. */
class GetGameSessionUseCaseTest {
    private final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
    private final GetGameSessionUseCase useCase = new GetGameSessionUseCase(sessions);

    @Test
    void returnsTheHostsOwnSession() {
        GameSession saved = launch();
        // Check that the use case returns the same session for the host
        assertEquals(saved, useCase.execute(HOST, saved.id()));
    }

    @Test
    void anotherHostsSessionLooksExactlyLikeAMissingOne() {
        GameSession saved = launch();

        // Another host should not be able to see the session of the first host, and a
        // missing session should look the same
        var unowned = assertThrows(GameSessionNotFoundException.class,
                () -> useCase.execute(OTHER_HOST, saved.id()));
        var missing = assertThrows(GameSessionNotFoundException.class, () -> useCase.execute(HOST, 999));

        assertEquals("We couldn't find that game session.", unowned.getMessage());
        assertEquals(unowned.getMessage(), missing.getMessage());
    }

    @ParameterizedTest
    @ValueSource(longs = { 0, -1, Long.MIN_VALUE })
    void rejectsInvalidIds(long invalidId) {
        var host = assertThrows(InvalidSessionRequestException.class, () -> useCase.execute(invalidId, 1));
        var session = assertThrows(InvalidSessionRequestException.class, () -> useCase.execute(HOST, invalidId));

        // black-box testing: rejects invalid host and session IDs with the same message
        assertEquals("Host ID must be positive", host.getMessage());
        assertEquals("Session ID must be positive", session.getMessage());
    }

    @Test
    void rejectsAMissingGateway() {
        // null gateway should be rejected in the constructor
        assertThrows(IllegalArgumentException.class, () -> new GetGameSessionUseCase(null));
    }

    private GameSession launch() {
        return sessions.createIfJoinCodeFree(
                NewGameSession.launch(configuration(CONFIGURATION, HOST), new JoinCode("482915"), NOW))
                .orElseThrow();
    }
}
