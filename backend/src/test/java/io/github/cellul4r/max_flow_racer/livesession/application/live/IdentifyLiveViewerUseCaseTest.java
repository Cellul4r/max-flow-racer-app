package io.github.cellul4r.max_flow_racer.livesession.application.live;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.clock;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.PIN;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.cookie;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.launch;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Optional;
import java.util.OptionalLong;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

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
class IdentifyLiveViewerUseCaseTest {
    private final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
    private final InMemoryParticipantRepository participants = new InMemoryParticipantRepository(sessions);
    private final JoinSessionUseCase join = new JoinSessionUseCase(participants, participants,
            new ScriptedSeatTokenGenerator(), new ScriptedAvatarPicker(), clock(), new RecordingLiveUpdates());
    private final IdentifyLiveViewerUseCase useCase = new IdentifyLiveViewerUseCase(participants);
    private final GameSession game = launch(sessions, PIN);
    private final Participant alex = join.execute(PIN, "Alex", Optional.empty()).participant();

    @Test
    void aSeatCookieIdentifiesThePlayerOfTheirGame() {
        assertEquals(Optional.of(new LiveViewer.Player(alex.id(), game.id())),
                useCase.execute(cookie(1), OptionalLong.empty()));
    }

    @Test
    void theOwnerHeaderIdentifiesTheHost() {
        assertEquals(Optional.of(new LiveViewer.Host(HOST)), useCase.execute(Optional.empty(), OptionalLong.of(HOST)));
    }

    @Test
    void theHostComesFirstWhenBothAreSent() {
        assertEquals(Optional.of(new LiveViewer.Host(HOST)), useCase.execute(cookie(1), OptionalLong.of(HOST)));
    }

    @Test
    void nobodyIsIdentifiedWithoutACookieOrAHeader() {
        assertEquals(Optional.empty(), useCase.execute(Optional.empty(), OptionalLong.empty()));
    }

    @Test
    void aCookieOfNoSeatIsNotAPlayer() {
        assertEquals(Optional.empty(), useCase.execute(cookie(9), OptionalLong.empty()));
    }

    @Test
    void aMalformedCookieIsNotAPlayer() {
        assertEquals(Optional.empty(), useCase.execute(Optional.of("not a token"), OptionalLong.empty()));
    }

    @Test
    void aRemovedPlayerIsNoLongerIdentified() {
        new RemovePlayerUseCase(participants, clock(), new RecordingLiveUpdates()).execute(HOST, game.id(), alex.id());

        assertEquals(Optional.empty(), useCase.execute(cookie(1), OptionalLong.empty()));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -3})
    void aHostIdThatIsNotPositiveIsRefused(long hostId) {
        assertEquals(Optional.empty(), useCase.execute(cookie(1), OptionalLong.of(hostId)));
    }

    @Test
    void needsTheSeats() {
        assertThrows(IllegalArgumentException.class, () -> new IdentifyLiveViewerUseCase(null));
    }

    @Test
    void refusesMissingArguments() {
        assertThrows(IllegalArgumentException.class, () -> useCase.execute(null, OptionalLong.empty()));
        assertThrows(IllegalArgumentException.class, () -> useCase.execute(Optional.empty(), null));
    }
}
