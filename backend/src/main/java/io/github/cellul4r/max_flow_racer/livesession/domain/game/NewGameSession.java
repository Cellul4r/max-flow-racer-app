package io.github.cellul4r.max_flow_racer.livesession.domain.game;

import java.time.Instant;
import java.util.Optional;
import java.util.OptionalLong;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameSettings;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundSchedule;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundState;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;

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
                .map(round -> SessionRound.pending(round.roundNumber(), round.problemId(), round.timeLimitMinutes()))
                .toList();
        return new NewGameSession(configuration.ownerId(), configuration.id(), joinCode, configuration.settings(),
                now, new RoundSchedule<>(rounds));
    }

    /**
     * The host is away from the launch until they first watch the game (owner,
     * 2026-12-22). Usually that is a moment later, well within the grace. A
     * host who never opens the game's page would otherwise never leave it
     * either, and the lobby would keep its join code.
     */
    public HostAbsence hostAbsence() {
        return HostAbsence.since(launchedAt);
    }

    /**
     * The session as saved under the ID the database gave it. A new session
     * always starts in {@link SessionState#LOBBY}, where players can join.
     */
    public GameSession withId(long id) {
        return new GameSession(id, hostId, OptionalLong.of(sourceConfigurationId), joinCode, settings,
                SessionState.LOBBY, launchedAt, schedule, hostAbsence(), Optional.empty());
    }
}
