package io.github.cellul4r.max_flow_racer.livesession.framework.config;

import java.security.SecureRandom;
import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.LoadGameConfigurationGateway;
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
 * Picks the real class behind each live-session port. This is the only place
 * that knows the JPA adapter exists; the use cases see only their gateways.
 */
@Configuration
public class LiveSessionConfiguration {

    /** One adapter serves both session gateways. */
    @Bean
    GameSessionRepository gameSessionRepository(GameSessionJpaRepository sessions) {
        return new JpaGameSessionPersistenceAdapter(sessions);
    }

    /** SecureRandom, so the next join code can't be predicted from earlier ones. */
    @Bean
    JoinCodeGenerator joinCodeGenerator() {
        return new RandomJoinCodeGenerator(new SecureRandom());
    }

    @Bean
    LaunchSessionUseCase launchSessionUseCase(LoadGameConfigurationGateway configurations,
            CreateGameSessionGateway sessions, JoinCodeGenerator codes, Clock clock) {
        return new LaunchSessionUseCase(configurations, sessions, codes, clock);
    }

    @Bean
    GetGameSessionUseCase getGameSessionUseCase(LoadGameSessionGateway sessions) {
        return new GetGameSessionUseCase(sessions);
    }
}
