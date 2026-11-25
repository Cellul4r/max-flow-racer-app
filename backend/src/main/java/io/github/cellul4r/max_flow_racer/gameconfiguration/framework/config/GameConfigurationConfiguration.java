package io.github.cellul4r.max_flow_racer.gameconfiguration.framework.config;

import java.time.Clock;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.ConfigurationSnapshotFactory;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.CreateGameConfigurationUseCase;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.DeleteGameConfigurationUseCase;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommandValidator;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GetGameConfigurationUseCase;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.ListGameConfigurationsUseCase;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.UpdateGameConfigurationUseCase;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.CreateGameConfigurationGateway;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.DeleteGameConfigurationGateway;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.GameConfigurationRepository;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.LoadGameConfigurationGateway;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.UpdateGameConfigurationGateway;
import io.github.cellul4r.max_flow_racer.gameconfiguration.infrastructure.persistence.JpaGameConfigurationPersistenceAdapter;
import io.github.cellul4r.max_flow_racer.gameconfiguration.infrastructure.persistence.repository.GameConfigurationJpaRepository;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GraphGenerator;
import io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.repository.GraphProblemJpaRepository;

/**
 * Registers game configuration persistence and its use cases only when a
 * database is configured. The {@code test} and {@code openapi} profiles start
 * without a DataSource, so no JPA repositories exist there.
 *
 * <p>The single repository bean satisfies every role gateway; each use case
 * asks only for the roles it calls.
 */
@Configuration
@ConditionalOnProperty(name = "spring.datasource.url")
public class GameConfigurationConfiguration {

    @Bean
    public GameConfigurationRepository gameConfigurationRepository(
            GameConfigurationJpaRepository configurations, GraphProblemJpaRepository problems) {
        return new JpaGameConfigurationPersistenceAdapter(configurations, problems);
    }

    @Bean
    public GameConfigurationCommandValidator gameConfigurationCommandValidator() {
        return new GameConfigurationCommandValidator();
    }

    @Bean
    public ConfigurationSnapshotFactory configurationSnapshotFactory(GraphGenerator graphGenerator) {
        return new ConfigurationSnapshotFactory(graphGenerator);
    }

    @Bean
    public CreateGameConfigurationUseCase createGameConfigurationUseCase(CreateGameConfigurationGateway gateway,
            GameConfigurationCommandValidator validator, ConfigurationSnapshotFactory snapshots, Clock clock) {
        return new CreateGameConfigurationUseCase(gateway, validator, snapshots, clock);
    }

    @Bean
    public GetGameConfigurationUseCase getGameConfigurationUseCase(LoadGameConfigurationGateway gateway) {
        return new GetGameConfigurationUseCase(gateway);
    }

    @Bean
    public ListGameConfigurationsUseCase listGameConfigurationsUseCase(LoadGameConfigurationGateway gateway) {
        return new ListGameConfigurationsUseCase(gateway);
    }

    @Bean
    public UpdateGameConfigurationUseCase updateGameConfigurationUseCase(LoadGameConfigurationGateway loadGateway,
            UpdateGameConfigurationGateway updateGateway, GameConfigurationCommandValidator validator,
            ConfigurationSnapshotFactory snapshots, Clock clock) {
        return new UpdateGameConfigurationUseCase(loadGateway, updateGateway, validator, snapshots, clock);
    }

    @Bean
    public DeleteGameConfigurationUseCase deleteGameConfigurationUseCase(DeleteGameConfigurationGateway gateway) {
        return new DeleteGameConfigurationUseCase(gateway);
    }
}
