package io.github.cellul4r.max_flow_racer.livesession.application.support;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.CONFIGURATION;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.NOW;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.configuration;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.NewGameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.SeatToken;

/**
 * Shared setup for the lobby use-case tests: the host's game in the lobby
 * with PIN {@value #PIN}, and known seat tokens. The clock and host come from
 * {@link LiveSessionUseCaseFixtures}.
 */
public final class LobbyUseCaseFixtures {
    public static final String PIN = "482915";
    public static final String OTHER_PIN = "777777";
    public static final String TITLE = "Friday race";

    private LobbyUseCaseFixtures() {
    }

    /** The n-th scripted seat token: n as 43 digits, which is valid base64url. */
    public static SeatToken token(int n) {
        return new SeatToken("%043d".formatted(n));
    }

    /** The cookie a browser sends after getting the n-th token. */
    public static Optional<String> cookie(int n) {
        return Optional.of(token(n).value());
    }

    /** Launches the host's configuration in the lobby with the given PIN. */
    public static GameSession launch(InMemoryGameSessionRepository sessions, String pin) {
        return sessions.createIfJoinCodeFree(
                NewGameSession.launch(configuration(CONFIGURATION, HOST), new JoinCode(pin), NOW)).orElseThrow();
    }
}
