package io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway;

import java.util.List;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;

/** Owner-scoped reads of saved configuration snapshots. */
public interface LoadGameConfigurationGateway {

    /**
     * Returns empty for both missing configurations and configurations owned by
     * someone else.
     */
    Optional<GameConfiguration> findByIdAndOwnerId(long id, long ownerId);

    /** Returns only the owner's configurations, in the adapter's defined order. */
    List<GameConfiguration> findAllByOwnerId(long ownerId);
}
