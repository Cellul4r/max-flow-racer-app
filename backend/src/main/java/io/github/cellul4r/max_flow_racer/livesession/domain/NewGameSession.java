package io.github.cellul4r.max_flow_racer.livesession.domain;

import java.time.Instant;
import java.util.OptionalLong;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameSettings;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundSchedule;

/**
 * A session about to be saved, before the database gives it an ID.
 */
public record NewGameSession(
        long hostId,
        long sourceConfigurationId,
        JoinCode joinCode,
        GameSettings settings,
        Instant launchedAt,
        RoundSchedule<SessionRound> schedule) {

    public NewGameSession {
        if (hostId <= 0) {
            throw new IllegalArgumentException("Host ID must be positive");
        }
        if (sourceConfigurationId <= 0) {
            throw new IllegalArgumentException("Source configuration ID must be positive");
        }
        if (joinCode == null || settings == null || launchedAt == null || schedule == null) {
            throw new IllegalArgumentException("New session values must not be null");
        }
    }

    /**
     * FR-016, FR-018: freezes a copy of the configuration's settings and
     * rounds. The configuration's owner hosts the session, and every round
     * waits as {@link RoundState#PENDING}. Settings and rounds are immutable
     * values, so later edits to the configuration cannot reach this copy.
     */
    public static NewGameSession launch(GameConfiguration configuration, JoinCode joinCode, Instant now) {
        if (configuration == null || joinCode == null || now == null) {
            throw new IllegalArgumentException("Launch values must not be null");
        }
        var rounds = configuration.rounds().stream()
                .map(round -> new SessionRound(round.roundNumber(), round.problemId(), round.timeLimitMinutes(),
                        RoundState.PENDING))
                .toList();
        return new NewGameSession(configuration.ownerId(), configuration.id(), joinCode, configuration.settings(),
                now, new RoundSchedule<>(rounds));
    }

    /**
     * The session as saved under the ID the database gave it. A new session
     * always starts in {@link SessionState#LOBBY}, where players can join.
     */
    public GameSession withId(long id) {
        return new GameSession(id, hostId, OptionalLong.of(sourceConfigurationId), joinCode, settings,
                SessionState.LOBBY, launchedAt, schedule);
    }
}
