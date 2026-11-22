package io.github.cellul4r.max_flow_racer.gameconfiguration.application;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.ExistingProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.PreviewProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.port.GameConfigurationRepository;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.port.GameConfigurationRepository.ConfigurationToSave;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.port.GameConfigurationRepository.NewProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.port.GameConfigurationRepository.ProblemToSave;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.port.GameConfigurationRepository.RetainedProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.port.GameConfigurationRepository.RoundToSave;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundConfiguration;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GraphGenerator;

/**
 * Owner-scoped application operations. The presentation adapter supplies the
 * authenticated owner ID.
 */
public final class GameConfigurationUseCase {
    private final GameConfigurationRepository repository;
    private final GraphGenerator graphGenerator;
    private final Clock clock;

    public GameConfigurationUseCase(GameConfigurationRepository repository, GraphGenerator graphGenerator,
            Clock clock) {
        if (repository == null || graphGenerator == null || clock == null) {
            throw new IllegalArgumentException("Game configuration dependencies must not be null");
        }
        this.repository = repository;
        this.graphGenerator = graphGenerator;
        this.clock = clock;
    }

    public GameConfiguration create(long ownerId, GameConfigurationCommand command) {
        requirePositiveInputId(ownerId, "Owner ID");
        validateCommand(command, Set.of(), false);

        List<RoundToSave> rounds = prepareRounds(command);
        Instant now = clock.instant();
        return repository.create(configuration(ownerId, command, 0, now, now, rounds));
    }

    public GameConfiguration getById(long ownerId, long id) {
        requirePositiveInputId(ownerId, "Owner ID");
        requirePositiveInputId(id, "Configuration ID");
        return repository.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(GameConfigurationNotFoundException::new);
    }

    public List<GameConfiguration> getAllByOwnerId(long ownerId) {
        requirePositiveInputId(ownerId, "Owner ID");
        return List.copyOf(repository.findAllByOwnerId(ownerId));
    }

    public GameConfiguration updateById(
            long ownerId, long id, long expectedRevision, GameConfigurationCommand command) {
        requirePositiveInputId(ownerId, "Owner ID");
        requirePositiveInputId(id, "Configuration ID");
        if (expectedRevision < 0) {
            throw new InvalidGameConfigurationException("Expected revision must not be negative");
        }
        GameConfiguration previous = getById(ownerId, id);
        if (previous.revision() != expectedRevision) {
            throw new GameConfigurationConflictException("Game configuration revision has changed");
        }
        if (expectedRevision == Long.MAX_VALUE) {
            throw new GameConfigurationConflictException("Game configuration revision is exhausted");
        }
        Set<Long> existingProblemIds = previous.rounds().stream()
                .map(RoundConfiguration::problemId)
                .collect(Collectors.toSet());
        validateCommand(command, existingProblemIds, command != null && command.difficulty() == previous.difficulty());

        List<RoundToSave> rounds = prepareRounds(command);
        Instant now = clock.instant();
        Instant updatedAt = now.isBefore(previous.updatedAt()) ? previous.updatedAt() : now;
        ConfigurationToSave configuration = configuration(previous.ownerId(), command,
                expectedRevision + 1, previous.createdAt(), updatedAt, rounds);
        return repository.updateIfRevisionMatches(id, expectedRevision, configuration)
                .orElseThrow(() -> new GameConfigurationConflictException("Game configuration revision has changed"));
    }

    public void deleteById(long ownerId, long id) {
        requirePositiveInputId(ownerId, "Owner ID");
        requirePositiveInputId(id, "Configuration ID");

        if (!repository.deleteByIdAndOwnerId(id, ownerId)) {
            throw new GameConfigurationNotFoundException();
        }
    }

    private void validateCommand(GameConfigurationCommand command, Set<Long> existingProblemIds,
            boolean allowExisting) {
        if (command == null) {
            throw new InvalidGameConfigurationException("Game configuration command must not be null");
        }
        if (command.title() == null || command.title().isBlank()) {
            throw new InvalidGameConfigurationException("Configuration title must not be null or blank");
        }
        if (command.difficulty() == null || command.mode() == null) {
            throw new InvalidGameConfigurationException("Difficulty and game mode must not be null");
        }
        if (command.mode() == GameMode.GUIDED && command.penaltiesEnabled()) {
            throw new InvalidGameConfigurationException("Penalties can only be enabled in Challenge Mode");
        }
        if (command.rounds().isEmpty() || command.rounds().size() > 3) {
            throw new InvalidGameConfigurationException("Configuration must contain between 1 and 3 rounds");
        }
        for (int index = 0; index < command.rounds().size(); index++) {
            var round = command.rounds().get(index);
            if (round.roundNumber() != index + 1 || round.timeLimitMinutes() <= 0) {
                throw new InvalidGameConfigurationException(
                        "Rounds must be ordered and numbered from 1, with positive time limits in minutes");
            }
            switch (round.problemSelection()) {
                case null -> throw new InvalidGameConfigurationException("Every round requires a problem selection");
                case PreviewProblem preview -> {
                    if (!GraphGenerator.VERSION.equals(preview.generatorVersion())) {
                        throw new InvalidGameConfigurationException("Unsupported problem generator version");
                    }
                }
                case ExistingProblem existing -> {
                    if (!allowExisting || !existingProblemIds.contains(existing.problemId())) {
                        throw new InvalidGameConfigurationException(
                                "Existing problems must belong to this configuration and retain its difficulty");
                    }
                }
            }
        }
    }

    private List<RoundToSave> prepareRounds(GameConfigurationCommand command) {
        var rounds = new ArrayList<RoundToSave>();
        for (var round : command.rounds()) {
            ProblemToSave problem = switch (round.problemSelection()) {
                case ExistingProblem existing -> new RetainedProblem(existing.problemId());
                case PreviewProblem preview -> new NewProblem(
                        graphGenerator.generate(command.difficulty(), preview.requestedSeed()));
            };
            rounds.add(new RoundToSave(round.roundNumber(), round.timeLimitMinutes(), problem));
        }
        return List.copyOf(rounds);
    }

    private ConfigurationToSave configuration(long ownerId, GameConfigurationCommand command,
            long revision, Instant createdAt, Instant updatedAt, List<RoundToSave> rounds) {
        return new ConfigurationToSave(ownerId, command.title(), command.description(), command.difficulty(),
                command.mode(), command.penaltiesEnabled(), command.spectatingEnabled(), revision,
                createdAt, updatedAt, rounds);
    }

    private void requirePositiveInputId(long id, String name) {
        if (id <= 0) {
            throw new InvalidGameConfigurationException(name + " must be positive");
        }
    }
}
