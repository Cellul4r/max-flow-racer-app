package io.github.cellul4r.max_flow_racer.gameconfiguration.application;

import java.util.List;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.LoadGameConfigurationGateway;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;

/** Lists an owner's configurations in the gateway's order as an immutable copy. */
public final class ListGameConfigurationsUseCase {
    private final LoadGameConfigurationGateway gateway;

    public ListGameConfigurationsUseCase(LoadGameConfigurationGateway gateway) {
        if (gateway == null) {
            throw new IllegalArgumentException("Game configuration dependencies must not be null");
        }
        this.gateway = gateway;
    }

    public List<GameConfiguration> execute(long ownerId) {
        InputIds.requirePositive(ownerId, "Owner ID");
        return List.copyOf(gateway.findAllByOwnerId(ownerId));
    }
}
