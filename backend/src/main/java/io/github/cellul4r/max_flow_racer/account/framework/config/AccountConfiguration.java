package io.github.cellul4r.max_flow_racer.account.framework.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.github.cellul4r.max_flow_racer.account.application.RegisterAccountUseCase;
import io.github.cellul4r.max_flow_racer.account.application.gateway.CreateAccountGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.PasswordHasher;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.JpaAccountPersistenceAdapter;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.AccountJpaRepository;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.PasswordCredentialJpaRepository;
import io.github.cellul4r.max_flow_racer.account.infrastructure.security.Argon2PasswordHasher;

@Configuration
public class AccountConfiguration {

    @Bean
    public CreateAccountGateway createAccountGateway(AccountJpaRepository accounts,
            PasswordCredentialJpaRepository passwords) {
        return new JpaAccountPersistenceAdapter(accounts, passwords);
    }

    @Bean
    public PasswordHasher passwordHasher() {
        return new Argon2PasswordHasher();
    }

    @Bean
    public RegisterAccountUseCase registerAccountUseCase(PasswordHasher hasher, CreateAccountGateway accounts,
            Clock clock) {
        return new RegisterAccountUseCase(hasher, accounts, clock);
    }
}
