package io.github.cellul4r.max_flow_racer.account.framework.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.util.HashMap;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.session.MapSessionRepository;
import org.springframework.transaction.PlatformTransactionManager;

import io.github.cellul4r.max_flow_racer.account.application.LogInUseCase;
import io.github.cellul4r.max_flow_racer.account.application.RegisterAccountUseCase;
import io.github.cellul4r.max_flow_racer.account.application.gateway.AccountEmailsGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.BackgroundWork;
import io.github.cellul4r.max_flow_racer.account.application.gateway.PasswordHasher;
import io.github.cellul4r.max_flow_racer.account.application.support.SentEmails;
import io.github.cellul4r.max_flow_racer.account.application.support.WaitingWork;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.AccountJpaRepository;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.EmailLinkJpaRepository;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.GoogleLoginJpaRepository;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.PasswordCredentialJpaRepository;
import io.github.cellul4r.max_flow_racer.account.infrastructure.security.LimitedPasswordHasher;
import io.github.cellul4r.max_flow_racer.config.ClockConfiguration;
import tools.jackson.databind.json.JsonMapper;

/**
 * Wiring only: the Spring Data repositories, the saved logins and the emails are
 * stand-ins because no database or email service runs here. Real persistence is
 * covered by {@code JpaAccountPersistenceAdapterTest}.
 */
class AccountConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(ClockConfiguration.class, AccountConfiguration.class)
            .withBean(JsonMapper.class, JsonMapper::new)
            .withBean(AccountJpaRepository.class, () -> mock(AccountJpaRepository.class))
            .withBean(PasswordCredentialJpaRepository.class, () -> mock(PasswordCredentialJpaRepository.class))
            .withBean(GoogleLoginJpaRepository.class, () -> mock(GoogleLoginJpaRepository.class))
            .withBean(EmailLinkJpaRepository.class, () -> mock(EmailLinkJpaRepository.class))
            .withBean(PlatformTransactionManager.class, () -> mock(PlatformTransactionManager.class))
            .withBean(BackgroundWork.class, WaitingWork::new)
            .withBean(AccountEmailsGateway.class, SentEmails::new)
            .withBean(MapSessionRepository.class, () -> new MapSessionRepository(new HashMap<>()));

    @Test
    void registersTheRegisterAccountUseCase() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(RegisterAccountUseCase.class);
        });
    }

    @Test
    void registersTheLogInUseCase() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(LogInUseCase.class);
        });
    }

    /** Without the limit, many requests together could use up the server's memory. */
    @Test
    void limitsHowManyPasswordsAreHashedAtOnce() {
        runner.run(context -> assertThat(context.getBean(PasswordHasher.class))
                .isInstanceOf(LimitedPasswordHasher.class));
    }
}
