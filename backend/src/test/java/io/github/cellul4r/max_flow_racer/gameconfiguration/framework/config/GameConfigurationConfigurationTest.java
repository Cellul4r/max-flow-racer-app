package io.github.cellul4r.max_flow_racer.gameconfiguration.framework.config;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.github.cellul4r.max_flow_racer.config.ClockConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.CreateGameConfigurationUseCase;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.DeleteGameConfigurationUseCase;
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
import io.github.cellul4r.max_flow_racer.problem.framework.config.ProblemConfiguration;
import io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.repository.GraphProblemJpaRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Wiring only: the Spring Data repositories are stand-ins because no database
 * runs here. Real persistence behaviour is covered by
 * JpaGameConfigurationPersistenceAdapterTest.
 */
class GameConfigurationConfigurationTest {

    private static final List<Class<?>> GATEWAYS = List.of(LoadGameConfigurationGateway.class,
            CreateGameConfigurationGateway.class, UpdateGameConfigurationGateway.class,
            DeleteGameConfigurationGateway.class);
    private static final List<Class<?>> USE_CASES = List.of(CreateGameConfigurationUseCase.class,
            GetGameConfigurationUseCase.class, ListGameConfigurationsUseCase.class,
            UpdateGameConfigurationUseCase.class, DeleteGameConfigurationUseCase.class);

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(ClockConfiguration.class, ProblemConfiguration.class,
                    GameConfigurationConfiguration.class);

    @Test
    void registersNoGameConfigurationBeansWithoutADatasourceUrl() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(GameConfigurationRepository.class);
            GATEWAYS.forEach(gateway -> assertThat(context).doesNotHaveBean(gateway));
            USE_CASES.forEach(useCase -> assertThat(context).doesNotHaveBean(useCase));
        });
    }

    @Test
    void wiresOneJpaRepositoryForEveryGatewayAndEachUseCaseWhenADatasourceUrlIsConfigured() {
        runner.withPropertyValues("spring.datasource.url=jdbc:postgresql://localhost:5432/unused")
                .withBean(GameConfigurationJpaRepository.class, () -> mock(GameConfigurationJpaRepository.class))
                .withBean(GraphProblemJpaRepository.class, () -> mock(GraphProblemJpaRepository.class))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    GameConfigurationRepository repository = context.getBean(GameConfigurationRepository.class);
                    assertThat(repository).isInstanceOf(JpaGameConfigurationPersistenceAdapter.class);
                    GATEWAYS.forEach(gateway -> assertThat(context.getBean(gateway)).isSameAs(repository));
                    USE_CASES.forEach(useCase -> assertThat(context).hasSingleBean(useCase));
                });
    }

    @Test
    void providesAUtcSystemClock() {
        runner.run(context -> assertThat(context.getBean(Clock.class).getZone()).isEqualTo(ZoneOffset.UTC));
    }
}
