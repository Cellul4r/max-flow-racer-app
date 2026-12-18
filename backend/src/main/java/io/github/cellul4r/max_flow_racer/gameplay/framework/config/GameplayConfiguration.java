package io.github.cellul4r.max_flow_racer.gameplay.framework.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.PlayerAttemptRepository;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundAttemptsGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundDoorGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundProblemGateway;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.JpaPlayerAttemptPersistenceAdapter;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.JpaRoundAttemptsAdapter;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.repository.AttemptCommandJpaRepository;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.repository.AugmentationStepJpaRepository;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.repository.PlayerAttemptJpaRepository;

/**
 * Picks the real class behind each gameplay port. The round lookup and the
 * round door come from live-session's configuration, so gameplay never
 * depends on live-session; live-session's end-round transaction uses the
 * round's attempts from here.
 * LS-5 adds the move rules, the runner, and the six use cases here.
 */
@Configuration
public class GameplayConfiguration {

    /**
     * One adapter serves loading and saving. Declared as the combined type, so
     * a bean that needs only one role finds it even when Spring creates that
     * bean first.
     */
    @Bean
    PlayerAttemptRepository playerAttemptRepository(PlayerAttemptJpaRepository attempts,
            AugmentationStepJpaRepository steps, AttemptCommandJpaRepository commands,
            RoundProblemGateway roundProblems, RoundDoorGateway roundDoor, Clock clock) {
        return new JpaPlayerAttemptPersistenceAdapter(attempts, steps, commands, roundProblems, roundDoor, clock);
    }

    /** Ending a round reads and closes its attempts through this port, inside live-session's transaction. */
    @Bean
    RoundAttemptsGateway roundAttemptsGateway(PlayerAttemptJpaRepository attempts) {
        return new JpaRoundAttemptsAdapter(attempts);
    }
}
