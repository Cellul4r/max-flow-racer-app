package io.github.cellul4r.max_flow_racer.livesession.application.game;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.LoadGameConfigurationGateway;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.JoinCodeUnavailableException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.LaunchConfigurationNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.game.CreateGameSessionGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.JoinCodeGenerator;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.NewGameSession;

/**
 * Launches one of the host's saved configurations as a new live session
 * (FR-016, FR-018, FR-029, FR-030). The configuration is frozen into the
 * session at the server time and the session opens in the lobby with a join
 * code. A code already held by an unfinished session is drawn again, at most
 * {@value #MAX_CODE_DRAWS} times in all.
 */
public final class LaunchSessionUseCase {
    static final int MAX_CODE_DRAWS = 5;

    private final LoadGameConfigurationGateway configurations;
    private final CreateGameSessionGateway sessions;
    private final JoinCodeGenerator codes;
    private final Clock clock;

    public LaunchSessionUseCase(LoadGameConfigurationGateway configurations, CreateGameSessionGateway sessions,
            JoinCodeGenerator codes, Clock clock) {
        if (configurations == null || sessions == null || codes == null || clock == null) {
            throw new IllegalArgumentException("Launch session dependencies must not be null");
        }
        this.configurations = configurations;
        this.sessions = sessions;
        this.codes = codes;
        this.clock = clock;
    }

    public GameSession execute(long hostId, long configurationId) {
        SessionInputIds.requirePositive(hostId, "Host ID");
        SessionInputIds.requirePositive(configurationId, "Configuration ID");
        GameConfiguration configuration = configurations.findByIdAndOwnerId(configurationId, hostId)
                .orElseThrow(LaunchConfigurationNotFoundException::new);
        Instant now = clock.instant();
        for (int draw = 0; draw < MAX_CODE_DRAWS; draw++) {
            Optional<GameSession> saved =
                    sessions.createIfJoinCodeFree(NewGameSession.launch(configuration, codes.next(), now));
            if (saved.isPresent()) {
                return saved.get();
            }
        }
        throw new JoinCodeUnavailableException();
    }
}
