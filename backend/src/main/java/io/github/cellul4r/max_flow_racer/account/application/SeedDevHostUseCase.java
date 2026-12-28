package io.github.cellul4r.max_flow_racer.account.application;

import java.time.Clock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.cellul4r.max_flow_racer.account.application.gateway.DevHostAccountGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.PasswordHasher;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.Password;

/**
 * Seeds account 1 with an email and password from {@code .env.dev} in the {@code dev}
 * profile (WEB-12a), so games created before login pages exist stay reachable.
 * Never logs the password or email.
 */
public final class SeedDevHostUseCase {
    private static final Logger LOG = LoggerFactory.getLogger(SeedDevHostUseCase.class);

    private final PasswordHasher hasher;
    private final DevHostAccountGateway gateway;
    private final Clock clock;

    public SeedDevHostUseCase(PasswordHasher hasher, DevHostAccountGateway gateway, Clock clock) {
        if (hasher == null || gateway == null || clock == null) {
            throw new IllegalArgumentException("Seed dev host dependencies must not be null");
        }
        this.hasher = hasher;
        this.gateway = gateway;
        this.clock = clock;
    }

    public void execute(String rawEmail, String rawPassword) {
        boolean hasEmail = rawEmail != null && !rawEmail.isBlank();
        boolean hasPassword = rawPassword != null && !rawPassword.isBlank();
        if (!hasEmail && !hasPassword) {
            return;
        }
        if (!hasEmail) {
            throw new IllegalStateException("Set DEV_HOST_EMAIL together with DEV_HOST_PASSWORD.");
        }
        if (!hasPassword) {
            throw new IllegalStateException("Set DEV_HOST_PASSWORD together with DEV_HOST_EMAIL.");
        }
        Email.validate(rawEmail).ifPresent(problem -> {
            throw new IllegalStateException("Invalid DEV_HOST_EMAIL: " + problem.message());
        });
        Password.validate(rawPassword).ifPresent(problem -> {
            throw new IllegalStateException("Invalid DEV_HOST_PASSWORD: " + problem.message());
        });
        Email email = Email.of(rawEmail);
        Password password = Password.of(rawPassword);
        gateway.upsertHostOne(email, hasher.hash(password), clock.instant());
        LOG.info("Development host 1 is ready for login.");
    }
}
