package io.github.cellul4r.max_flow_racer.gameconfiguration.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave.RoundToSave;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.LoadGameConfigurationGateway;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.UpdateGameConfigurationGateway;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.InvalidGameConfigurationException;

/**
 * Replaces an owned configuration under optimistic concurrency: the caller's
 * expected revision must match, and a successful update increments it by one.
 */
public final class UpdateGameConfigurationUseCase {
    private final LoadGameConfigurationGateway loadGateway;
    private final UpdateGameConfigurationGateway updateGateway;
    private final GameConfigurationCommandValidator validator;
    private final ConfigurationSnapshotFactory snapshots;
    private final Clock clock;

    public UpdateGameConfigurationUseCase(LoadGameConfigurationGateway loadGateway,
            UpdateGameConfigurationGateway updateGateway, GameConfigurationCommandValidator validator,
            ConfigurationSnapshotFactory snapshots, Clock clock) {
        if (loadGateway == null || updateGateway == null || validator == null || snapshots == null
                || clock == null) {
            throw new IllegalArgumentException("Game configuration dependencies must not be null");
        }
        this.loadGateway = loadGateway;
        this.updateGateway = updateGateway;
        this.validator = validator;
        this.snapshots = snapshots;
        this.clock = clock;
    }

    public GameConfiguration execute(long ownerId, long id, long expectedRevision, GameConfigurationCommand command) {
        InputIds.requirePositive(ownerId, "Owner ID");
        InputIds.requirePositive(id, "Configuration ID");
        if (expectedRevision < 0) {
            throw new InvalidGameConfigurationException("Expected revision must not be negative");
        }
        GameConfiguration previous = loadGateway.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(GameConfigurationNotFoundException::new);
        if (previous.revision() != expectedRevision) {
            throw new GameConfigurationConflictException("Game configuration revision has changed");
        }
        if (expectedRevision == Long.MAX_VALUE) {
            throw new GameConfigurationConflictException("Game configuration revision is exhausted");
        }
        validator.validateForUpdate(command, previous);

        List<RoundToSave> rounds = snapshots.prepareRounds(command);
        Instant now = clock.instant();
        Instant updatedAt = now.isBefore(previous.updatedAt()) ? previous.updatedAt() : now;
        ConfigurationToSave configuration = snapshots.assemble(previous.ownerId(), command,
                expectedRevision + 1, previous.createdAt(), updatedAt, rounds);
        return updateGateway.updateIfRevisionMatches(id, expectedRevision, configuration)
                .orElseThrow(() -> new GameConfigurationConflictException("Game configuration revision has changed"));
    }
}
