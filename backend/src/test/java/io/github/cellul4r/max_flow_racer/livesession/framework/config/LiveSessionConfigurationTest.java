package io.github.cellul4r.max_flow_racer.livesession.framework.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.github.cellul4r.max_flow_racer.config.ClockConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.GameConfigurationRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.GetGameSessionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.LaunchSessionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.CreateGameSessionGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.GameSessionRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.LoadGameSessionGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.JoinCodeGenerator;
import io.github.cellul4r.max_flow_racer.livesession.domain.RandomJoinCodeGenerator;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.JpaGameSessionPersistenceAdapter;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.GameSessionJpaRepository;

/**
 * Wiring only: the Spring Data repository and the configuration gateway are
 * stand-ins because no database runs here. Real persistence is covered by
 * JpaGameSessionPersistenceAdapterTest and LiveSessionApiIntegrationTest.
 */
class LiveSessionConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(ClockConfiguration.class, LiveSessionConfiguration.class)
            .withBean(GameSessionJpaRepository.class, () -> mock(GameSessionJpaRepository.class))
            .withBean(GameConfigurationRepository.class, () -> mock(GameConfigurationRepository.class));

    @Test
    void wiresOneJpaAdapterForBothSessionGateways() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            GameSessionRepository repository = context.getBean(GameSessionRepository.class);
            assertThat(repository).isInstanceOf(JpaGameSessionPersistenceAdapter.class);
            assertThat(context.getBean(CreateGameSessionGateway.class)).isSameAs(repository);
            assertThat(context.getBean(LoadGameSessionGateway.class)).isSameAs(repository);
        });
    }

    @Test
    void drawsJoinCodesFromTheRandomGenerator() {
        runner.run(context -> assertThat(context.getBean(JoinCodeGenerator.class))
                .isInstanceOf(RandomJoinCodeGenerator.class));
    }

    @Test
    void registersTheLaunchAndGetUseCases() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(LaunchSessionUseCase.class);
            assertThat(context).hasSingleBean(GetGameSessionUseCase.class);
        });
    }
}
