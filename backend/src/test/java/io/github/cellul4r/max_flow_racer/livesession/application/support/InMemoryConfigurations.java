package io.github.cellul4r.max_flow_racer.livesession.application.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.LoadGameConfigurationGateway;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;

/** Saved configurations, found only by their own ID and owner, like the real adapter. */
public final class InMemoryConfigurations implements LoadGameConfigurationGateway {
    private final List<GameConfiguration> configurations = new ArrayList<>();
    private int loads;

    public void add(GameConfiguration configuration) {
        configurations.add(configuration);
    }

    public int loads() {
        return loads;
    }

    @Override
    public Optional<GameConfiguration> findByIdAndOwnerId(long id, long ownerId) {
        loads++;
        return configurations.stream()
                .filter(configuration -> configuration.id() == id && configuration.ownerId() == ownerId)
                .findFirst();
    }

    @Override
    public List<GameConfiguration> findAllByOwnerId(long ownerId) {
        loads++;
        return configurations.stream().filter(configuration -> configuration.ownerId() == ownerId).toList();
    }
}
