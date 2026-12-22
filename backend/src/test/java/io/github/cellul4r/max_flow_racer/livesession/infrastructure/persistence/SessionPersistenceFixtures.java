package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence;

import java.time.Instant;
import java.util.stream.IntStream;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameSettings;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundSchedule;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.NewGameSession;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;

/** Launched sessions for the persistence tests. */
public final class SessionPersistenceFixtures {
    public static final long HOST = 42;
    public static final long OTHER_HOST = 99;
    public static final Instant SAVED = Instant.parse("2026-12-01T09:00:00Z");
    public static final Instant NOW = Instant.parse("2026-12-03T10:15:30Z");
    public static final GameSettings SETTINGS = new GameSettings("Friday race", "Rounds before lunch",
            Difficulty.MEDIUM, GameMode.CHALLENGE, true, false);

    private SessionPersistenceFixtures() {
    }

    /**
     * A session launched from configuration {@code configurationId}, whose
     * round n uses {@code problemIds[n - 1]} for 5 * n minutes.
     */
    public static NewGameSession launched(long configurationId, String code, long... problemIds) {
        var rounds = IntStream.range(0, problemIds.length)
                .mapToObj(i -> new RoundConfiguration(configurationId, i + 1, problemIds[i], 5 * (i + 1)))
                .toList();
        var configuration = new GameConfiguration(configurationId, HOST, SETTINGS, 0, SAVED, SAVED,
                new RoundSchedule<>(rounds));
        return NewGameSession.launch(configuration, new JoinCode(code), NOW);
    }
}
