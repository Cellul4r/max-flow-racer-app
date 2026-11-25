package io.github.cellul4r.max_flow_racer.gameconfiguration.domain;

import java.time.Instant;
import java.util.List;

/**
 * A saved configuration snapshot. Its settings ({@link GameSettings}) and
 * rounds ({@link RoundSchedule}) are valid by construction; the remaining
 * checks guard technical integrity and signal programming or data errors.
 * Graph existence is checked by the save use case.
 */
public record GameConfiguration(
        long id,
        long ownerId,
        GameSettings settings,
        long revision,
        Instant createdAt,
        Instant updatedAt,
        RoundSchedule<RoundConfiguration> schedule) {

    public GameConfiguration {
        if (id <= 0) {
            throw new IllegalArgumentException("Configuration ID must be positive");
        }
        if (ownerId <= 0) {
            throw new IllegalArgumentException("Owner ID must be positive");
        }
        if (settings == null) {
            throw new IllegalArgumentException("Configuration settings must not be null");
        }
        if (revision < 0) {
            throw new IllegalArgumentException("Configuration revision must not be negative");
        }
        if (createdAt == null || updatedAt == null) {
            throw new IllegalArgumentException("Configuration timestamps must not be null");
        }
        if (updatedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("Updated time must not precede creation time");
        }
        if (schedule == null) {
            throw new IllegalArgumentException("Configuration rounds must not be null");
        }
        for (RoundConfiguration round : schedule.rounds()) {
            if (round.configurationId() != id) {
                throw new IllegalArgumentException("Every round must belong to this configuration");
            }
        }
    }

    /** The scheduled rounds in order, as an unmodifiable list. */
    public List<RoundConfiguration> rounds() {
        return schedule.rounds();
    }
}
