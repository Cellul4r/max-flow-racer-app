package io.github.cellul4r.max_flow_racer.gameconfiguration.framework.config;

import java.time.Clock;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationUseCase;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.port.GameConfigurationRepository;
import io.github.cellul4r.max_flow_racer.gameconfiguration.infrastructure.persistence.JpaGameConfigurationRepositoryAdapter;
import io.github.cellul4r.max_flow_racer.gameconfiguration.infrastructure.persistence.repository.GameConfigurationJpaRepository;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GraphGenerator;
import io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.repository.GraphProblemJpaRepository;

/**
 * Registers game configuration persistence and its use case only when a
 * database is configured. The {@code test} and {@code openapi} profiles start
 * without a DataSource, so no JPA repositories exist there.
 */
@Configuration
@ConditionalOnProperty(name = "spring.datasource.url")
public class GameConfigurationConfiguration {

    @Bean
    public GameConfigurationRepository gameConfigurationRepository(
            GameConfigurationJpaRepository configurations, GraphProblemJpaRepository problems) {
        return new JpaGameConfigurationRepositoryAdapter(configurations, problems);
    }

    @Bean
    public GameConfigurationUseCase gameConfigurationUseCase(GameConfigurationRepository repository,
            GraphGenerator graphGenerator, Clock clock) {
        return new GameConfigurationUseCase(repository, graphGenerator, clock);
    }
}
