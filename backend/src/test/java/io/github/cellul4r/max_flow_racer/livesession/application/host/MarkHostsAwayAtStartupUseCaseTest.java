package io.github.cellul4r.max_flow_racer.livesession.application.host;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.CONFIGURATION;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.NOW;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.clock;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.configuration;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryGameSessionRepository;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.HostAbsence;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.NewGameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;

/**
 * LS-7c, decision 5: who watches is kept in memory, so after a restart no
 * host is watching. Every unfinished game whose host was present counts its
 * host as away from the startup; their first watch ends it.
 */
class MarkHostsAwayAtStartupUseCaseTest {
    private static final Instant STARTUP = NOW.plusSeconds(60);

    private final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();

    @Test
    void marksEveryUnfinishedGameWhoseHostWasPresent() {
        GameSession present = launch("111111");
        GameSession awayEarlier = launch("222222");
        GameSession finished = launch("333333");
        GameSession neverWatched = launch("444444");
        sessions.hostReturned(present.id(), HOST);
        sessions.hostReturned(awayEarlier.id(), HOST);
        sessions.hostLeft(awayEarlier.id(), HOST, NOW.plusSeconds(30));
        sessions.changeState(finished.id(), SessionState.FINISHED);
        GameSession finishedBefore = sessions.byId(finished.id()).orElseThrow();

        int marked = new MarkHostsAwayAtStartupUseCase(sessions, Clock.fixed(STARTUP, ZoneOffset.UTC)).execute();

        assertEquals(1, marked);
        assertEquals(HostAbsence.since(STARTUP), sessions.byId(present.id()).orElseThrow().hostAbsence());
        assertEquals(HostAbsence.since(NOW.plusSeconds(30)),
                sessions.byId(awayEarlier.id()).orElseThrow().hostAbsence());
        assertEquals(HostAbsence.since(NOW), sessions.byId(neverWatched.id()).orElseThrow().hostAbsence(),
                "a restart gives a host who never watched no new 7 minutes");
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
