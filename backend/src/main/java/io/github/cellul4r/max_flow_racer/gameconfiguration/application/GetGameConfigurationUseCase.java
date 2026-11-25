package io.github.cellul4r.max_flow_racer.gameconfiguration.application;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.LoadGameConfigurationGateway;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;

/** Reads one owned configuration; unowned ones are reported as missing. */
public final class GetGameConfigurationUseCase {
    private final LoadGameConfigurationGateway gateway;

    public GetGameConfigurationUseCase(LoadGameConfigurationGateway gateway) {
        if (gateway == null) {
            throw new IllegalArgumentException("Game configuration dependencies must not be null");
        }
        this.gateway = gateway;
    }

    public GameConfiguration execute(long ownerId, long id) {
        InputIds.requirePositive(ownerId, "Owner ID");
        InputIds.requirePositive(id, "Configuration ID");
        return gateway.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(GameConfigurationNotFoundException::new);
    }
}
