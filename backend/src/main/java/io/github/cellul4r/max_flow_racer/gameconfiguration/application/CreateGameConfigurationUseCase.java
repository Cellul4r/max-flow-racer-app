package io.github.cellul4r.max_flow_racer.gameconfiguration.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave.RoundToSave;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.CreateGameConfigurationGateway;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;

/** Creates an owner's configuration at revision 0. The presentation adapter supplies the owner ID. */
public final class CreateGameConfigurationUseCase {
    private final CreateGameConfigurationGateway gateway;
    private final GameConfigurationCommandValidator validator;
    private final ConfigurationSnapshotFactory snapshots;
    private final Clock clock;

    public CreateGameConfigurationUseCase(CreateGameConfigurationGateway gateway,
            GameConfigurationCommandValidator validator, ConfigurationSnapshotFactory snapshots, Clock clock) {
        if (gateway == null || validator == null || snapshots == null || clock == null) {
            throw new IllegalArgumentException("Game configuration dependencies must not be null");
        }
        this.gateway = gateway;
        this.validator = validator;
        this.snapshots = snapshots;
        this.clock = clock;
    }

    public GameConfiguration execute(long ownerId, GameConfigurationCommand command) {
        InputIds.requirePositive(ownerId, "Owner ID");
        validator.validateForCreate(command);

        List<RoundToSave> rounds = snapshots.prepareRounds(command);
        Instant now = clock.instant();
        return gateway.create(snapshots.assemble(ownerId, command, 0, now, now, rounds));
    }
}
