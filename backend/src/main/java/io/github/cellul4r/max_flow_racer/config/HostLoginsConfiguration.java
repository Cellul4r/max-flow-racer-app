package io.github.cellul4r.max_flow_racer.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.github.cellul4r.max_flow_racer.account.application.CheckLoginUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.HostLoginsGateway;

/**
 * Connects two modules that don't know each other: live games ask whether a
 * host is still logged in, and accounts know the answer (HOST-AUTH HA-4).
 */
@Configuration
public class HostLoginsConfiguration {

    @Bean
    HostLoginsGateway hostLoginsGateway(CheckLoginUseCase check) {
        return new AccountLogins(check);
    }

    private record AccountLogins(CheckLoginUseCase check) implements HostLoginsGateway {
        @Override
        public boolean isLoggedIn(String loginId) {
            return check.isLoggedIn(loginId);
        }

        @Override
        public boolean keepLoggedIn(String loginId) {
            return check.keepLoggedIn(loginId);
        }
    }
}
