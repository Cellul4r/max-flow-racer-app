package io.github.cellul4r.max_flow_racer.gameconfiguration.domain;

import java.time.Instant;
import java.util.List;

/**
 * A saved configuration snapshot. Its settings are valid by construction
 * ({@link GameSettings}); the remaining checks guard technical integrity and
 * signal programming or data errors. Graph existence is checked by the save
 * use case.
 */
public record GameConfiguration(
        long id,
        long ownerId,
        GameSettings settings,
        long revision,
        Instant createdAt,
        Instant updatedAt,
        List<RoundConfiguration> rounds) {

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
        if (rounds == null || rounds.isEmpty() || rounds.size() > 3) {
            throw new IllegalArgumentException("Configuration must contain between 1 and 3 rounds");
        }
        for (int index = 0; index < rounds.size(); index++) {
            RoundConfiguration round = rounds.get(index);
            if (round == null) {
                throw new IllegalArgumentException("Configuration rounds must not contain null entries");
            }
            if (round.configurationId() != id) {
                throw new IllegalArgumentException("Every round must belong to this configuration");
            }
            if (round.roundNumber() != index + 1) {
                throw new IllegalArgumentException(
                        "Configuration rounds must be ordered and numbered consecutively starting at 1");
            }
        }
        rounds = List.copyOf(rounds);
    }
}
