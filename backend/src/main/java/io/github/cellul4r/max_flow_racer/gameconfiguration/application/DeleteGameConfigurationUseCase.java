package io.github.cellul4r.max_flow_racer.gameconfiguration.application;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.DeleteGameConfigurationGateway;

/** Deletes an owned configuration; unowned ones are reported as missing. */
public final class DeleteGameConfigurationUseCase {
    private final DeleteGameConfigurationGateway gateway;

    public DeleteGameConfigurationUseCase(DeleteGameConfigurationGateway gateway) {
        if (gateway == null) {
            throw new IllegalArgumentException("Game configuration dependencies must not be null");
        }
        this.gateway = gateway;
    }

    public void execute(long ownerId, long id) {
        InputIds.requirePositive(ownerId, "Owner ID");
        InputIds.requirePositive(id, "Configuration ID");

        if (!gateway.deleteByIdAndOwnerId(id, ownerId)) {
            throw new GameConfigurationNotFoundException();
        }
    }
}
