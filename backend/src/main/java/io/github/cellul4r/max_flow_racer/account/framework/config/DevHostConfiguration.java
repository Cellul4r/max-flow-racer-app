package io.github.cellul4r.max_flow_racer.account.framework.config;

import java.time.Clock;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import io.github.cellul4r.max_flow_racer.account.application.SeedDevHostUseCase;
import io.github.cellul4r.max_flow_racer.account.application.gateway.DevHostAccountGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.PasswordHasher;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.JpaDevHostAccountAdapter;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.AccountJpaRepository;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.PasswordCredentialJpaRepository;

/** Seeds development host 1 from {@code .env.dev} only when the {@code dev} profile runs. */
@Configuration
@Profile("dev")
public class DevHostConfiguration {

    @Bean
    public DevHostAccountGateway devHostAccountGateway(AccountJpaRepository accounts,
            PasswordCredentialJpaRepository passwords) {
        return new JpaDevHostAccountAdapter(accounts, passwords);
    }

    @Bean
    public SeedDevHostUseCase seedDevHostUseCase(PasswordHasher hasher, DevHostAccountGateway gateway, Clock clock) {
        return new SeedDevHostUseCase(hasher, gateway, clock);
    }

    @Bean
    public ApplicationRunner seedDevHostRunner(
            SeedDevHostUseCase seedDevHost,
            @Value("${max-flow-racer.dev-host.email:}") String email,
            @Value("${max-flow-racer.dev-host.password:}") String password) {
        return args -> seedDevHost.execute(email, password);
    }
}
