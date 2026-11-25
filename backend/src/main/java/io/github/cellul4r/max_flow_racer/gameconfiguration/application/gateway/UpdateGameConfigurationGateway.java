package io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;

/** Replaces configurations under optimistic concurrency; see {@link GameConfigurationRepository}. */
public interface UpdateGameConfigurationGateway {

    /**
     * Atomically checks configuration ID, owner ID, and expected revision and
     * commits the replacement configuration, rounds, and new problems only if all
     * match. Assigns IDs only to new problems and preserves retained problem IDs.
     * Returns the saved snapshot on success, or empty on mismatch without writing
     * any rows. Supplied revision and timestamps are preserved; existing problems
     * remain immutable.
     */
    Optional<GameConfiguration> updateIfRevisionMatches(
            long id, long expectedRevision, ConfigurationToSave configuration);
}
