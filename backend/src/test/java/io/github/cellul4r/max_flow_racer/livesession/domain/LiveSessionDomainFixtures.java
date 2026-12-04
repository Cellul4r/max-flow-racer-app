package io.github.cellul4r.max_flow_racer.livesession.domain;

import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameSettings;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundSchedule;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.Difficulty;

/** A saved configuration to launch, and the session values that launching should produce. */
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

    /** The PENDING session rounds matching {@link #configuration(int)}. */
    static RoundSchedule<SessionRound> pendingRounds(int count) {
        return new RoundSchedule<>(IntStream.rangeClosed(1, count)
                .mapToObj(n -> new SessionRound(n, 40 + n, 5 * n, RoundState.PENDING))
                .toList());
    }
}
