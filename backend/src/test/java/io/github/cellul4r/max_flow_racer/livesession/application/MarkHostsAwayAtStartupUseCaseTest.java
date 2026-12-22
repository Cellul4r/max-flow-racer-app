package io.github.cellul4r.max_flow_racer.livesession.application;

import static io.github.cellul4r.max_flow_racer.livesession.application.LiveSessionUseCaseFixtures.CONFIGURATION;
import static io.github.cellul4r.max_flow_racer.livesession.application.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.LiveSessionUseCaseFixtures.NOW;
import static io.github.cellul4r.max_flow_racer.livesession.application.LiveSessionUseCaseFixtures.clock;
import static io.github.cellul4r.max_flow_racer.livesession.application.LiveSessionUseCaseFixtures.configuration;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.livesession.domain.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.HostAbsence;
import io.github.cellul4r.max_flow_racer.livesession.domain.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.NewGameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.SessionState;

/**
 * LS-7c, decision 5: who watches is kept in memory, so after a restart no
 * host is watching. Every unfinished game whose host was present counts its
 * host as away from the startup; their first watch ends it.
 */
class MarkHostsAwayAtStartupUseCaseTest {
    private final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();

    @Test
    void marksEveryUnfinishedGameWhoseHostWasPresent() {
        GameSession present = launch("111111");
        GameSession awayEarlier = launch("222222");
        GameSession finished = launch("333333");
        sessions.hostLeft(awayEarlier.id(), HOST, NOW.minusSeconds(30));
        sessions.changeState(finished.id(), SessionState.FINISHED);
        GameSession finishedBefore = sessions.byId(finished.id()).orElseThrow();

        int marked = new MarkHostsAwayAtStartupUseCase(sessions, clock()).execute();

        assertEquals(1, marked);
        assertEquals(HostAbsence.since(NOW), sessions.byId(present.id()).orElseThrow().hostAbsence());
        assertEquals(HostAbsence.since(NOW.minusSeconds(30)),
                sessions.byId(awayEarlier.id()).orElseThrow().hostAbsence());
        assertEquals(finishedBefore, sessions.byId(finished.id()).orElseThrow());
    }

    @Test
    void refusesMissingDependencies() {
        assertThrows(IllegalArgumentException.class, () -> new MarkHostsAwayAtStartupUseCase(null, clock()));
        assertThrows(IllegalArgumentException.class, () -> new MarkHostsAwayAtStartupUseCase(sessions, null));
    }

    private GameSession launch(String code) {
        return sessions.createIfJoinCodeFree(
                NewGameSession.launch(configuration(CONFIGURATION, HOST), new JoinCode(code), NOW)).orElseThrow();
    }
}
