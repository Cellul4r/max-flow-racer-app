package io.github.cellul4r.max_flow_racer.gameconfiguration.infrastructure.persistence;

import java.util.List;
import java.util.Optional;

import org.springframework.transaction.annotation.Transactional;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave.NewProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave.ProblemToSave;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave.RetainedProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave.RoundToSave;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.GameConfigurationRepository;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameSettings;
import io.github.cellul4r.max_flow_racer.gameconfiguration.infrastructure.persistence.entity.GameConfigurationEntity;
import io.github.cellul4r.max_flow_racer.gameconfiguration.infrastructure.persistence.entity.GameConfigurationEntity.RoundValues;
import io.github.cellul4r.max_flow_racer.gameconfiguration.infrastructure.persistence.repository.GameConfigurationJpaRepository;
import io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.GraphProblemEntityMapper;
import io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.repository.GraphProblemJpaRepository;

/**
 * JPA implementation of the configuration gateways. Each method runs in one
 * adapter-owned transaction covering the configuration, its rounds, and any
 * new problems, so a failure leaves every participating row unchanged.
 *
 * <p>Deliberately not component-scanned: test and OpenAPI-export runs start
 * without a DataSource, so no JPA repositories exist there. Register it
 * explicitly where persistence is configured.
 */
public class JpaGameConfigurationPersistenceAdapter implements GameConfigurationRepository {

    private final GameConfigurationJpaRepository configurations;
    private final GraphProblemJpaRepository problems;

    public JpaGameConfigurationPersistenceAdapter(GameConfigurationJpaRepository configurations,
            GraphProblemJpaRepository problems) {
        if (configurations == null || problems == null) {
            throw new IllegalArgumentException("Repositories must not be null");
        }
        this.configurations = configurations;
        this.problems = problems;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<GameConfiguration> findByIdAndOwnerId(long id, long ownerId) {
        return configurations.findByIdAndOwnerUserId(id, ownerId).map(GameConfigurationEntityMapper::toDomain);
    }

    /** Creation (ID) order. */
    @Override
    @Transactional(readOnly = true)
    public List<GameConfiguration> findAllByOwnerId(long ownerId) {
        return configurations.findAllByOwnerUserIdOrderByIdAsc(ownerId).stream()
                .map(GameConfigurationEntityMapper::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public GameConfiguration create(ConfigurationToSave configuration) {
        if (configuration.rounds().stream().anyMatch(round -> !(round.problem() instanceof NewProblem))) {
            throw new IllegalArgumentException("A new configuration accepts only new problems");
        }
        GameSettings settings = configuration.settings();
        GameConfigurationEntity entity = new GameConfigurationEntity(configuration.ownerId(),
                settings.title(), settings.description(), settings.difficulty(),
                settings.mode(), settings.penaltiesEnabled(), settings.spectatingEnabled(),
                configuration.revision(), configuration.createdAt(), configuration.updatedAt());
        for (RoundToSave round : configuration.rounds()) {
            entity.addRound(round.roundNumber(), problemId(configuration.ownerId(), round.problem()),
                    round.timeLimitMinutes());
        }
        return GameConfigurationEntityMapper.toDomain(configurations.saveAndFlush(entity));
    }

    /**
     * Claims the revision first, in one conditional statement, so a mismatch
     * returns empty before anything (including new problems) is written. The
     * claim clears the persistence context, so the entity is loaded afterwards.
     * Retained problem IDs are trusted: the caller validated them against the
     * snapshot it read, and the successful claim proves that snapshot's
     * revision is still current.
     */
    @Override
    @Transactional
    public Optional<GameConfiguration> updateIfRevisionMatches(long id, long expectedRevision,
            ConfigurationToSave configuration) {
        if (configurations.compareAndSetRevision(id, configuration.ownerId(), expectedRevision,
                configuration.revision()) == 0) {
            return Optional.empty();
        }
        GameConfigurationEntity entity = configurations.findByIdAndOwnerUserId(id, configuration.ownerId())
                .orElseThrow(() -> new IllegalStateException("Claimed configuration is missing: " + id));

        List<RoundValues> rounds = configuration.rounds().stream()
                .map(round -> new RoundValues(round.roundNumber(),
                        problemId(configuration.ownerId(), round.problem()), round.timeLimitMinutes()))
                .toList();
        GameSettings settings = configuration.settings();
        entity.updateDetails(settings.title(), settings.description(), settings.difficulty(),
                settings.mode(), settings.penaltiesEnabled(), settings.spectatingEnabled(),
                configuration.revision(), configuration.updatedAt());
        entity.replaceRounds(rounds);
        configurations.flush();
        return Optional.of(GameConfigurationEntityMapper.toDomain(entity));
    }

    /** Unreferenced problems are kept; problems are immutable and may be reused later. */
    @Override
    @Transactional
    public boolean deleteByIdAndOwnerId(long id, long ownerId) {
        return configurations.deleteByIdAndOwnerUserId(id, ownerId) > 0;
    }

    private long problemId(long ownerId, ProblemToSave problem) {
        return switch (problem) {
            case NewProblem newProblem ->
                problems.save(GraphProblemEntityMapper.toEntity(ownerId, newProblem.problem())).getId();
            case RetainedProblem retained -> retained.problemId();
        };
    }
}
