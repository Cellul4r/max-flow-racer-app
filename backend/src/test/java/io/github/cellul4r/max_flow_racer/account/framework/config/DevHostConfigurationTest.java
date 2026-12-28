package io.github.cellul4r.max_flow_racer.account.framework.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.github.cellul4r.max_flow_racer.account.application.SeedDevHostUseCase;
import io.github.cellul4r.max_flow_racer.account.application.gateway.PasswordHasher;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.AccountJpaRepository;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.PasswordCredentialJpaRepository;
import io.github.cellul4r.max_flow_racer.config.ClockConfiguration;

/** Dev-only seeding loads only when the {@code dev} profile is active. */
class DevHostConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(ClockConfiguration.class, DevHostConfiguration.class)
            .withBean(PasswordHasher.class, () -> mock(PasswordHasher.class))
            .withBean(AccountJpaRepository.class, () -> mock(AccountJpaRepository.class))
            .withBean(PasswordCredentialJpaRepository.class, () -> mock(PasswordCredentialJpaRepository.class));

    @Test
    void doesNothingOutsideDevProfile() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(SeedDevHostUseCase.class);
        });
    }

    @Test
    void registersDevHostSeederInDevProfile() {
        runner.withPropertyValues("spring.profiles.active=dev").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(SeedDevHostUseCase.class);
            assertThat(context).hasSingleBean(ApplicationRunner.class);
        });
    }
}
