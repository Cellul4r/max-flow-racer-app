package io.github.cellul4r.max_flow_racer.account.framework.config;

import java.time.Clock;
import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.github.cellul4r.max_flow_racer.account.application.LogInUseCase;
import io.github.cellul4r.max_flow_racer.account.application.RegisterAccountUseCase;
import io.github.cellul4r.max_flow_racer.account.application.gateway.AccountRepository;
import io.github.cellul4r.max_flow_racer.account.application.gateway.CreateAccountGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.FindPasswordLoginGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.PasswordHasher;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.JpaAccountPersistenceAdapter;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.AccountJpaRepository;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.PasswordCredentialJpaRepository;
import io.github.cellul4r.max_flow_racer.account.infrastructure.security.Argon2PasswordHasher;
import io.github.cellul4r.max_flow_racer.account.infrastructure.security.LimitedPasswordHasher;

@Configuration
public class AccountConfiguration {
    /** Each hash needs 19 MiB, so this many need about 76 MiB together. */
    private static final int HASHES_AT_ONCE = 4;
    /** About 60 people at the same moment all get their turn within this time. */
    private static final Duration LONGEST_WAIT = Duration.ofSeconds(2);

    @Bean
    public AccountRepository accountRepository(AccountJpaRepository accounts,
            PasswordCredentialJpaRepository passwords) {
        return new JpaAccountPersistenceAdapter(accounts, passwords);
    }

    @Bean
    public PasswordHasher passwordHasher() {
        return new LimitedPasswordHasher(new Argon2PasswordHasher(), HASHES_AT_ONCE, LONGEST_WAIT);
    }

    @Bean
    public RegisterAccountUseCase registerAccountUseCase(PasswordHasher hasher, CreateAccountGateway accounts,
            Clock clock) {
        return new RegisterAccountUseCase(hasher, accounts, clock);
    }

    @Bean
    public LogInUseCase logInUseCase(PasswordHasher hasher, FindPasswordLoginGateway logins) {
        return new LogInUseCase(hasher, logins);
    }
}
