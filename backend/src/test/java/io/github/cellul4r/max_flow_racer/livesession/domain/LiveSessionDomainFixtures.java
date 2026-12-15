package io.github.cellul4r.max_flow_racer.livesession.domain;

import java.time.Instant;
import java.util.List;
import java.util.OptionalLong;
import java.util.stream.IntStream;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameSettings;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundSchedule;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.Difficulty;

/**
 * A saved configuration to launch, the session values that launching should
 * produce, and a launched game whose rounds can be started and ended.
 */
final class LiveSessionDomainFixtures {
    static final long HOST = 12;
    static final long CONFIGURATION = 5;
    static final Instant SAVED = Instant.parse("2026-12-01T09:00:00Z");
    static final Instant NOW = Instant.parse("2026-12-03T10:15:30Z");
    static final JoinCode CODE = new JoinCode("482915");
    static final GameSettings SETTINGS = new GameSettings("Friday race", "Three rounds before lunch",
            Difficulty.HARD, GameMode.CHALLENGE, true, true);

    private LiveSessionDomainFixtures() {
    }

    /** Rounds 1..count with problem 40 + n and a time limit of 5 * n minutes. */
    static GameConfiguration configuration(int count) {
        List<RoundConfiguration> rounds = IntStream.rangeClosed(1, count)
                .mapToObj(n -> new RoundConfiguration(CONFIGURATION, n, 40 + n, 5 * n))
                .toList();
        return new GameConfiguration(CONFIGURATION, HOST, SETTINGS, 3, SAVED, SAVED, new RoundSchedule<>(rounds));
    }

    /** The server time the host first starts a round in the round tests. */
    static final Instant WHISTLE = Instant.parse("2026-12-07T10:00:00Z");

    /** A launched game in LOBBY with {@link #pendingRounds(int)}: round n has a limit of 5 * n minutes. */
    static GameSession lobbyGame(int rounds) {
        return new GameSession(1, HOST, OptionalLong.of(CONFIGURATION), CODE, SETTINGS, SessionState.LOBBY, NOW,
                pendingRounds(rounds));
    }

    /**
     * Round 1 of a one-round game, started at {@link #WHISTLE} (open from
     * WHISTLE + 5 s for 5 minutes) and ended for the reason at the time given.
     */
    static SessionRound endedRound(RoundEndReason reason, Instant endedAt) {
        return lobbyGame(1).startRound(1, 1, WHISTLE).endRound(1, reason, endedAt).rounds().get(0);
    }

    /** The PENDING session rounds matching {@link #configuration(int)}. */
    static RoundSchedule<SessionRound> pendingRounds(int count) {
        return new RoundSchedule<>(IntStream.rangeClosed(1, count)
                .mapToObj(n -> SessionRound.pending(n, 40 + n, 5 * n))
                .toList());
    }
}
