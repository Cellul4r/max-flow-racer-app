package io.github.cellul4r.max_flow_racer.gameconfiguration.framework.config;

import java.time.Clock;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.github.cellul4r.max_flow_racer.config.ClockConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationUseCase;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.port.GameConfigurationRepository;
import io.github.cellul4r.max_flow_racer.gameconfiguration.infrastructure.persistence.JpaGameConfigurationRepositoryAdapter;
import io.github.cellul4r.max_flow_racer.gameconfiguration.infrastructure.persistence.repository.GameConfigurationJpaRepository;
import io.github.cellul4r.max_flow_racer.problem.framework.config.ProblemConfiguration;
import io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.repository.GraphProblemJpaRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Wiring only: the Spring Data repositories are stand-ins because no database
 * runs here. Real persistence behaviour is covered by
 * JpaGameConfigurationRepositoryAdapterTest.
 */
class GameConfigurationConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(ClockConfiguration.class, ProblemConfiguration.class,
                    GameConfigurationConfiguration.class);

    @Test
    void registersNoGameConfigurationBeansWithoutADatasourceUrl() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(GameConfigurationRepository.class);
            assertThat(context).doesNotHaveBean(GameConfigurationUseCase.class);
        });
    }

    @Test
    void wiresTheJpaAdapterAndUseCaseWhenADatasourceUrlIsConfigured() {
        runner.withPropertyValues("spring.datasource.url=jdbc:postgresql://localhost:5432/unused")
                .withBean(GameConfigurationJpaRepository.class, () -> mock(GameConfigurationJpaRepository.class))
                .withBean(GraphProblemJpaRepository.class, () -> mock(GraphProblemJpaRepository.class))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).getBean(GameConfigurationRepository.class)
                            .isInstanceOf(JpaGameConfigurationRepositoryAdapter.class);
                    assertThat(context).hasSingleBean(GameConfigurationUseCase.class);
                });
    }

    @Test
    void providesAUtcSystemClock() {
        runner.run(context -> assertThat(context.getBean(Clock.class).getZone()).isEqualTo(ZoneOffset.UTC));
    }
}
