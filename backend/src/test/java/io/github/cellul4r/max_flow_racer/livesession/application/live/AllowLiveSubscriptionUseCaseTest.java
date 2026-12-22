package io.github.cellul4r.max_flow_racer.livesession.application.live;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.OTHER_HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.OTHER_PIN;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.PIN;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.launch;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryGameSessionRepository;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;

/** LS-6a: which game channels a live viewer may listen to, checked on every SUBSCRIBE. */
class AllowLiveSubscriptionUseCaseTest {
    private final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
    private final AllowLiveSubscriptionUseCase useCase = new AllowLiveSubscriptionUseCase(sessions);
    private final GameSession game = launch(sessions, PIN);
    private final GameSession otherGame = launch(sessions, OTHER_PIN);
    private final LiveViewer alex = new LiveViewer.Player(1, game.id());

    @Test
    void aPlayerHearsTheirOwnGame() {
        assertTrue(useCase.allows(alex, LiveChannel.everyone(game.id())));
    }

    @Test
    void aPlayerDoesNotHearTheHostsChannel() {
        assertFalse(useCase.allows(alex, LiveChannel.hostOnly(game.id())));
    }

    @Test
    void aPlayerDoesNotHearAnotherGame() {
        assertFalse(useCase.allows(alex, LiveChannel.everyone(otherGame.id())));
    }

    @Test
    void theHostHearsBothChannelsOfTheirGame() {
        LiveViewer host = new LiveViewer.Host(HOST);

        assertTrue(useCase.allows(host, LiveChannel.everyone(game.id())));
        assertTrue(useCase.allows(host, LiveChannel.hostOnly(game.id())));
    }

    @Test
    void anotherHostHearsNothingOfThisGame() {
        LiveViewer stranger = new LiveViewer.Host(OTHER_HOST);

        assertFalse(useCase.allows(stranger, LiveChannel.everyone(game.id())));
        assertFalse(useCase.allows(stranger, LiveChannel.hostOnly(game.id())));
    }

    @Test
    void theHostHearsNoGameThatDoesNotExist() {
        assertFalse(useCase.allows(new LiveViewer.Host(HOST), LiveChannel.everyone(999)));
    }

    @Test
    void needsItsArguments() {
        assertThrows(IllegalArgumentException.class, () -> new AllowLiveSubscriptionUseCase(null));
        assertThrows(IllegalArgumentException.class, () -> useCase.allows(null, LiveChannel.everyone(game.id())));
        assertThrows(IllegalArgumentException.class, () -> useCase.allows(alex, null));
    }

    @Test
    void viewersAndChannelsNeedPositiveIds() {
        assertThrows(IllegalArgumentException.class, () -> new LiveViewer.Player(0, 1));
        assertThrows(IllegalArgumentException.class, () -> new LiveViewer.Player(1, 0));
        assertThrows(IllegalArgumentException.class, () -> new LiveViewer.Host(0));
        assertThrows(IllegalArgumentException.class, () -> LiveChannel.everyone(0));
    }
}
