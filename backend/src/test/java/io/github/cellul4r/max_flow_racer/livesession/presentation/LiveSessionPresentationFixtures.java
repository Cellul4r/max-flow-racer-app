package io.github.cellul4r.max_flow_racer.livesession.presentation;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.OptionalLong;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameSettings;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundSchedule;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;

/** Saved sessions as the use cases return them, for the web-layer tests. */
public final class LiveSessionPresentationFixtures {
    public static final long HOST = 7;
    public static final Instant LAUNCHED = Instant.parse("2026-12-04T09:30:00Z");
    /** When the web layer answers: the fixed time of {@link ServerClock}. */
    public static final Instant SERVER_TIME = Instant.parse("2026-12-04T10:00:00Z");
    /** When the host started round 1 of {@link #startedSession}: 2 seconds before {@link #SERVER_TIME}. */
    public static final Instant WHISTLE = SERVER_TIME.minusSeconds(2);

    private LiveSessionPresentationFixtures() {
    }

    /** A LOBBY session with code 012345 and two PENDING rounds (problem 41 for 5 min, 42 for 10 min). */
    public static GameSession session(long id, OptionalLong source) {
        var settings = new GameSettings("Friday race", "Two rounds before lunch", Difficulty.MEDIUM,
                GameMode.CHALLENGE, true, false);
        var rounds = new RoundSchedule<>(List.of(
                SessionRound.pending(1, 41, 5),
                SessionRound.pending(2, 42, 10)));
        return new GameSession(id, HOST, source, new JoinCode("012345"), settings, SessionState.LOBBY, LAUNCHED,
                rounds);
    }

    /** {@link #session} with round 1 started at {@link #WHISTLE}: still counting down at {@link #SERVER_TIME}. */
    public static GameSession startedSession(long id) {
        return session(id, OptionalLong.of(5)).startRound(1, 1, WHISTLE);
    }

    /** {@link #startedSession} with round 1 ended by the host at {@link #SERVER_TIME}, during its countdown. */
    public static GameSession endedSession(long id) {
        return startedSession(id).endRound(1, RoundEndReason.HOST, SERVER_TIME);
    }

    /** The application's clock in the web-layer tests, stopped at {@link #SERVER_TIME}. */
    @TestConfiguration
    public static class ServerClock {
        @Bean
        Clock clock() {
            return Clock.fixed(SERVER_TIME, ZoneOffset.UTC);
        }
    }
}
