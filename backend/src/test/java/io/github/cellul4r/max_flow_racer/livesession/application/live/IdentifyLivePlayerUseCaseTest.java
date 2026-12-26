package io.github.cellul4r.max_flow_racer.livesession.application.live;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.clock;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.PIN;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.cookie;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.launch;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.livesession.application.player.JoinSessionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.player.RemovePlayerUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryGameSessionRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryParticipantRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ScriptedAvatarPicker;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ScriptedSeatTokenGenerator;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;

/** LS-6a: who is opening a live connection, checked once on STOMP's CONNECT. */
class IdentifyLivePlayerUseCaseTest {
    private final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
    private final InMemoryParticipantRepository participants = new InMemoryParticipantRepository(sessions);
    private final JoinSessionUseCase join = new JoinSessionUseCase(participants, participants,
            new ScriptedSeatTokenGenerator(), new ScriptedAvatarPicker(), clock(), new RecordingLiveUpdates());
    private final IdentifyLivePlayerUseCase useCase = new IdentifyLivePlayerUseCase(participants);
    private final GameSession game = launch(sessions, PIN);
    private final Participant alex = join.execute(PIN, "Alex", Optional.empty()).participant();

    @Test
    void aSeatCookieIdentifiesThePlayerOfTheirGame() {
        assertEquals(Optional.of(new LiveViewer.Player(alex.id(), game.id())),
                useCase.execute(cookie(1)));
    }

    @Test
    void nobodyIsIdentifiedWithoutACookie() {
        assertEquals(Optional.empty(), useCase.execute(Optional.empty()));
    }

    @Test
    void aCookieOfNoSeatIsNotAPlayer() {
        assertEquals(Optional.empty(), useCase.execute(cookie(9)));
    }

    @Test
    void aMalformedCookieIsNotAPlayer() {
        assertEquals(Optional.empty(), useCase.execute(Optional.of("not a token")));
    }

    @Test
    void aRemovedPlayerIsNoLongerIdentified() {
        new RemovePlayerUseCase(participants, clock(), new RecordingLiveUpdates()).execute(HOST, game.id(), alex.id());

        assertEquals(Optional.empty(), useCase.execute(cookie(1)));
    }

    @Test
    void needsTheSeats() {
        assertThrows(IllegalArgumentException.class, () -> new IdentifyLivePlayerUseCase(null));
    }

    @Test
    void refusesAMissingArgument() {
        assertThrows(IllegalArgumentException.class, () -> useCase.execute(null));
    }
}
