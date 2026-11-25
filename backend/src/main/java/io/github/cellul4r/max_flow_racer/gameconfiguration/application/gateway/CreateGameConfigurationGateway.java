package io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;

/** Inserts new configurations; see {@link GameConfigurationRepository} for the shared contract. */
public interface CreateGameConfigurationGateway {

    /**
     * Atomically inserts a new configuration, rounds, and problems and returns the
     * saved snapshot with assigned configuration/problem IDs. Never overwrites an
     * existing configuration. Creation data has revision 0 and only NewProblem
     * selections.
     */
    GameConfiguration create(ConfigurationToSave configuration);
}
