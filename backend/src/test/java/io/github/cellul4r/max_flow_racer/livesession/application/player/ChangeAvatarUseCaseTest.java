package io.github.cellul4r.max_flow_racer.livesession.application.player;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.NOW;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.clock;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.livesession.application.error.player.InvalidPlayerInputException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.NotInLobbyException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.SeatNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryGameSessionRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryParticipantRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ScriptedAvatarPicker;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ScriptedSeatTokenGenerator;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;

/** FR-003: a player may change the avatar the game gave them while the game is in its lobby. */
class ChangeAvatarUseCaseTest {
    private final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
    private final InMemoryParticipantRepository participants = new InMemoryParticipantRepository(sessions);
    private final RecordingLiveUpdates live = new RecordingLiveUpdates();
    private final JoinSessionUseCase join = new JoinSessionUseCase(participants, participants,
            new ScriptedSeatTokenGenerator(), new ScriptedAvatarPicker(Avatar.STAR), clock(), live);
    private final ChangeAvatarUseCase useCase = new ChangeAvatarUseCase(participants, live);
    private final GameSession game = launch(sessions, PIN);
    private final Participant alex = join.execute(PIN, "Alex", Optional.empty()).participant();

    @Test
    void changesOnlyTheAvatar() {
        Participant changed = useCase.execute(cookie(1), Avatar.HEXAGON);

        assertEquals(alex.withAvatar(Avatar.HEXAGON), changed);
        // the stored seat changed too
        assertEquals(changed, participants.findActiveBySession(game.id()).getFirst());
    }

    @Test
    void theNewAvatarIsAnnouncedToTheLobby() {
        Participant changed = useCase.execute(cookie(1), Avatar.HEXAGON);

        assertEquals(new RecordingLiveUpdates.AvatarChanged(changed), live.announced().getLast());
    }

    @Test
    void aRefusedChangeIsNotAnnounced() {
        int joinedOnly = live.announced().size();
        sessions.changeState(game.id(), SessionState.IN_ROUND);

        assertThrows(NotInLobbyException.class, () -> useCase.execute(cookie(1), Avatar.HEXAGON));
        assertThrows(SeatNotFoundException.class, () -> useCase.execute(Optional.empty(), Avatar.HEXAGON));

        assertEquals(joinedOnly, live.announced().size());
    }

    @Test
    void noWorkingCookieMeansNotInTheGame() {
        assertThrows(SeatNotFoundException.class, () -> useCase.execute(Optional.empty(), Avatar.HEXAGON));
        assertThrows(SeatNotFoundException.class, () -> useCase.execute(Optional.of("garbage"), Avatar.HEXAGON));
    }

    @Test
    void aRemovedPlayerCannotChangeTheirAvatar() {
        participants.removeFromLobby(game.id(), HOST, alex.id(), NOW);

        assertThrows(SeatNotFoundException.class, () -> useCase.execute(cookie(1), Avatar.HEXAGON));
    }

    @Test
    void aMissingAvatarAsksForOne() {
        var error = assertThrows(InvalidPlayerInputException.class, () -> useCase.execute(cookie(1), null));

        assertEquals("Choose an avatar.", error.getMessage());
        assertEquals(Avatar.STAR, participants.findActiveBySession(game.id()).getFirst().avatar());
    }

    @Test
    void theAvatarIsFixedOnceTheGameStarts() {
        sessions.changeState(game.id(), SessionState.IN_ROUND);

        var error = assertThrows(NotInLobbyException.class, () -> useCase.execute(cookie(1), Avatar.HEXAGON));

        assertEquals("You can only change your avatar before the game starts.", error.getMessage());
        assertEquals(Avatar.STAR, participants.findActiveBySession(game.id()).getFirst().avatar());
    }

    @Test
    void rejectsAMissingGateway() {
        assertThrows(IllegalArgumentException.class, () -> new ChangeAvatarUseCase(null, live));
        assertThrows(IllegalArgumentException.class, () -> new ChangeAvatarUseCase(participants, null));
    }
}
