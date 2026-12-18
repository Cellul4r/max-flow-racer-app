package io.github.cellul4r.max_flow_racer.gameplay.framework.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.github.cellul4r.max_flow_racer.config.ClockConfiguration;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.LoadPlayerAttemptGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.PlayerAttemptRepository;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundAttemptsGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundDoorGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundProblemGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.SavePlayerAttemptGateway;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.JpaPlayerAttemptPersistenceAdapter;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.JpaRoundAttemptsAdapter;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.repository.AttemptCommandJpaRepository;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.repository.AugmentationStepJpaRepository;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.repository.PlayerAttemptJpaRepository;

/**
 * Wiring only: the Spring Data repositories, the round lookup, and the
 * round door are stand-ins because no database runs here. Real persistence is covered by
 * JpaPlayerAttemptPersistenceAdapterTest.
 */
class GameplayConfigurationTest {

    private final ApplicationContextRunner runner = withStandIns(new ApplicationContextRunner()
            .withUserConfiguration(ClockConfiguration.class, GameplayConfiguration.class));

    private static ApplicationContextRunner withStandIns(ApplicationContextRunner runner) {
        return runner
                .withBean(PlayerAttemptJpaRepository.class, () -> mock(PlayerAttemptJpaRepository.class))
                .withBean(AugmentationStepJpaRepository.class, () -> mock(AugmentationStepJpaRepository.class))
                .withBean(AttemptCommandJpaRepository.class, () -> mock(AttemptCommandJpaRepository.class))
                .withBean(RoundProblemGateway.class, () -> mock(RoundProblemGateway.class))
                .withBean(RoundDoorGateway.class, () -> mock(RoundDoorGateway.class));
    }

    @Test
    void wiresOneJpaAdapterForLoadingAndSavingAttempts() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            PlayerAttemptRepository repository = context.getBean(PlayerAttemptRepository.class);
            assertThat(repository).isInstanceOf(JpaPlayerAttemptPersistenceAdapter.class);
            assertThat(context.getBean(LoadPlayerAttemptGateway.class)).isSameAs(repository);
            assertThat(context.getBean(SavePlayerAttemptGateway.class)).isSameAs(repository);
        });
    }

    @Test
    void wiresTheRoundsAttemptsForEndingARound() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(RoundAttemptsGateway.class)).isInstanceOf(JpaRoundAttemptsAdapter.class);
        });
    }

    /**
     * A use case (LS-5) needs one role and may be created first: Spring then
     * matches by the bean method's declared type, so the bean must be declared
     * as the combined repository. Each role is checked alone, since asking for
     * one role first would create the bean and hide a missing other one.
     */
    @Test
    void givesTheLoadRoleToABeanCreatedBeforeIt() {
        createdFirst(Loader.class).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(Loader.class).attempts())
                    .isSameAs(context.getBean(PlayerAttemptRepository.class));
        });
    }

    @Test
    void givesTheSaveRoleToABeanCreatedBeforeIt() {
        createdFirst(Saver.class).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(Saver.class).attempts())
                    .isSameAs(context.getBean(PlayerAttemptRepository.class));
        });
    }

    private static ApplicationContextRunner createdFirst(Class<?> user) {
        return withStandIns(new ApplicationContextRunner()
                .withBean(user)
                .withUserConfiguration(ClockConfiguration.class, GameplayConfiguration.class));
    }

    record Loader(LoadPlayerAttemptGateway attempts) {
    }

    record Saver(SavePlayerAttemptGateway attempts) {
    }
}
