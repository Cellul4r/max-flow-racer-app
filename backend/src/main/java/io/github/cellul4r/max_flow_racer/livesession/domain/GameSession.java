package io.github.cellul4r.max_flow_racer.livesession.domain;

import java.time.Instant;
import java.util.List;
import java.util.OptionalLong;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameSettings;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundSchedule;

/**
 * A saved live session with its frozen settings and rounds (FR-018). The
 * source configuration is empty once that configuration has been deleted;
 * the session and its problems stay. The checks guard technical integrity.
 */
public record GameSession(
        long id,
        long hostId,
        OptionalLong sourceConfigurationId,
        JoinCode joinCode,
        GameSettings settings,
        SessionState state,
        Instant launchedAt,
        RoundSchedule<SessionRound> schedule) {

    public GameSession {
        if (id <= 0) {
            throw new IllegalArgumentException("Session ID must be positive");
        }
        if (hostId <= 0) {
            throw new IllegalArgumentException("Host ID must be positive");
        }
        if (sourceConfigurationId == null
                || (sourceConfigurationId.isPresent() && sourceConfigurationId.getAsLong() <= 0)) {
            throw new IllegalArgumentException("Source configuration ID must be empty or positive");
        }
        if (joinCode == null || settings == null || state == null || launchedAt == null || schedule == null) {
            throw new IllegalArgumentException("Session values must not be null");
        }
    }

    /** The frozen rounds in order, as an unmodifiable list. */
    public List<SessionRound> rounds() {
        return schedule.rounds();
    }
}
