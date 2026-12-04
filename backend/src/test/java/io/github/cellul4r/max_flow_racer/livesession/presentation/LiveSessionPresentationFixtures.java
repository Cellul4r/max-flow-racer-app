package io.github.cellul4r.max_flow_racer.livesession.presentation;

import java.time.Instant;
import java.util.List;
import java.util.OptionalLong;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameSettings;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundSchedule;
import io.github.cellul4r.max_flow_racer.livesession.domain.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.RoundState;
import io.github.cellul4r.max_flow_racer.livesession.domain.SessionRound;
import io.github.cellul4r.max_flow_racer.livesession.domain.SessionState;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.Difficulty;

/** Saved sessions as the use cases return them, for the web-layer tests. */
public final class LiveSessionPresentationFixtures {
    public static final long HOST = 7;
    public static final Instant LAUNCHED = Instant.parse("2026-12-04T09:30:00Z");

    private LiveSessionPresentationFixtures() {
    }

    /** A LOBBY session with code 012345 and two PENDING rounds (problem 41 for 5 min, 42 for 10 min). */
    public static GameSession session(long id, OptionalLong source) {
        var settings = new GameSettings("Friday race", "Two rounds before lunch", Difficulty.MEDIUM,
                GameMode.CHALLENGE, true, false);
        var rounds = new RoundSchedule<>(List.of(
                new SessionRound(1, 41, 5, RoundState.PENDING),
                new SessionRound(2, 42, 10, RoundState.PENDING)));
        return new GameSession(id, HOST, source, new JoinCode("012345"), settings, SessionState.LOBBY, LAUNCHED,
                rounds);
    }
}
