package io.github.cellul4r.max_flow_racer.livesession.application.support;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.stream.IntStream;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameSettings;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundSchedule;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.HostAbsence;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;

/**
 * Shared setup for the live-session use-case tests: a host's saved
 * two-round configuration, a fixed server time, and the session that
 * launching it should save.
 */
public final class LiveSessionUseCaseFixtures {
    public static final long HOST = 12;
    public static final long OTHER_HOST = 13;
    public static final long CONFIGURATION = 5;
    public static final Instant SAVED = Instant.parse("2026-12-01T09:00:00Z");
    public static final Instant NOW = Instant.parse("2026-12-03T10:15:30Z");
    public static final GameSettings SETTINGS = new GameSettings("Friday race", "Two rounds before lunch",
            Difficulty.MEDIUM, GameMode.CHALLENGE, true, false);

    private LiveSessionUseCaseFixtures() {
    }

    public static Clock clock() {
        return Clock.fixed(NOW, ZoneOffset.UTC);
    }

    /** Round 1 is problem 41 for 5 minutes; round 2 is problem 42 for 10 minutes. */
    public static GameConfiguration configuration(long id, long ownerId) {
        var rounds = IntStream.rangeClosed(1, 2)
                .mapToObj(n -> new RoundConfiguration(id, n, 40 + n, 5 * n))
                .toList();
        return new GameConfiguration(id, ownerId, SETTINGS, 4, SAVED, SAVED, new RoundSchedule<>(rounds));
    }

    /** What launching {@code configuration(CONFIGURATION, HOST)} at {@link #NOW} should save. */
    public static GameSession expectedSession(long id, String code) {
        var rounds = new RoundSchedule<>(java.util.List.of(
                SessionRound.pending(1, 41, 5),
                SessionRound.pending(2, 42, 10)));
        return new GameSession(id, HOST, OptionalLong.of(CONFIGURATION), new JoinCode(code), SETTINGS,
                SessionState.LOBBY, NOW, rounds, HostAbsence.since(NOW), Optional.empty());
    }
}
