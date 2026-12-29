package io.github.cellul4r.max_flow_racer.livesession.application.player;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.NOW;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.clock;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.livesession.application.error.player.InvalidPlayerInputException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.JoinRefusedException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.OpenSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.JoinLobbyGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.JoinResult;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryGameSessionRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryParticipantRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ScriptedAvatarPicker;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ScriptedSeatTokenGenerator;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.JoinRefusal;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Lobby;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.NewParticipant;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Nickname;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;

/**
 * FR-003 step 2, FR-031, FR-037: a player joins the lobby with the PIN and a
 * nickname, gets a random avatar and a seat token, and the same browser gets
 * its seat back.
 */
class JoinSessionUseCaseTest {
    private final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
    private final InMemoryParticipantRepository participants = new InMemoryParticipantRepository(sessions);
    private final ScriptedSeatTokenGenerator tokens = new ScriptedSeatTokenGenerator();
    private final RecordingLiveUpdates live = new RecordingLiveUpdates();
    private final JoinSessionUseCase useCase = new JoinSessionUseCase(participants, participants, tokens,
            new ScriptedAvatarPicker(Avatar.HEXAGON, Avatar.CIRCLE), clock(), live);
    private final GameSession game = launch(sessions, PIN);

    @Test
    void joinsWithTheNicknameARandomAvatarAndANewSeatToken() {
        JoinedSeat joined = useCase.execute(PIN, "Alex", Optional.empty());

        var expected = new Participant(1, game.id(), Nickname.of("Alex"), Avatar.HEXAGON, NOW);
        assertEquals(expected, joined.participant());
        assertEquals(Optional.of(token(1)), joined.newToken());
        assertTrue(joined.created());
        assertEquals(List.of(expected), participants.findActiveBySession(game.id()));
        // only the digest of the new token finds the seat
        assertEquals(expected, participants.findActiveSeat(token(1).digest()).orElseThrow().participant());
    }

    @Test
    void aNewPlayerIsAnnouncedToTheLobby() {
        JoinedSeat joined = useCase.execute(PIN, "Alex", Optional.empty());

        assertEquals(List.of(new RecordingLiveUpdates.PlayerJoined(joined.participant())), live.announced());
    }

    @Test
    void aBrowserGettingItsSeatBackIsNotAnnouncedAgain() {
        useCase.execute(PIN, "Alex", Optional.empty());

        useCase.execute(PIN, "Alex", cookie(1));

        assertEquals(1, live.announced().size());
    }

    @Test
    void aRefusedJoinIsNotAnnounced() {
        useCase.execute(PIN, "Alex", Optional.empty());

        assertThrows(JoinRefusedException.class, () -> useCase.execute(PIN, "alex", Optional.empty()));

        assertEquals(1, live.announced().size());
    }

    @Test
    void trimsTheNickname() {
        assertEquals(Nickname.of("Alex"), useCase.execute(PIN, "  Alex  ", Optional.empty()).participant().nickname());
    }

    @Test
    void eachNewPlayerGetsTheirOwnSeatToken() {
        useCase.execute(PIN, "Alex", Optional.empty());

        JoinedSeat ben = useCase.execute(PIN, "Ben", Optional.empty());

        assertEquals(Optional.of(token(2)), ben.newToken());
        assertEquals(Avatar.CIRCLE, ben.participant().avatar());
    }

    @Test
    void theSameBrowserGetsItsSeatBackWithoutANewToken() {
        JoinedSeat first = useCase.execute(PIN, "Alex", Optional.empty());

        // the browser sends its cookie; the nickname typed again does not matter
        JoinedSeat again = useCase.execute(PIN, "Someone else", cookie(1));

        assertEquals(first.participant(), again.participant());
        assertEquals(Optional.empty(), again.newToken());
        assertFalse(again.created());
        assertEquals(1, tokens.draws());
        assertEquals(1, participants.everyone().size());
        assertEquals(List.of(first.participant()), participants.findActiveBySession(game.id()));
    }

    @Test
    void theSameBrowserGetsItsSeatBackAfterTheGameStarted() {
        JoinedSeat first = useCase.execute(PIN, "Alex", Optional.empty());
        sessions.changeState(game.id(), SessionState.IN_ROUND);

        // FR-037: a valid reconnection is still allowed once new players are refused
        assertEquals(first.participant(), useCase.execute(PIN, "Alex", cookie(1)).participant());
    }

    @Test
    void aRemovedPlayerJoinsAgainAsANewPlayer() {
        JoinedSeat first = useCase.execute(PIN, "Alex", Optional.empty());
        participants.removeFromLobby(game.id(), HOST, first.participant().id(), NOW);

        JoinedSeat again = useCase.execute(PIN, "Alex", cookie(1));

        assertEquals(2, again.participant().id());
        assertEquals(Optional.of(token(2)), again.newToken());
    }

    @Test
    void aSeatInAnotherGameJoinsThisGameAsANewPlayer() {
        launch(sessions, OTHER_PIN);
        JoinedSeat elsewhere = useCase.execute(OTHER_PIN, "Alex", Optional.empty());

        JoinedSeat here = useCase.execute(PIN, "Alex", cookie(1));

        assertEquals(game.id(), here.participant().sessionId());
        assertTrue(here.created());
        assertFalse(here.participant().equals(elsewhere.participant()));
    }

    @Test
    void joiningAnotherGameFreesTheOldLobbyPlaceAndNickname() {
        GameSession oldGame = launch(sessions, OTHER_PIN);
        Participant old = useCase.execute(OTHER_PIN, "Alex", Optional.empty()).participant();

        Participant here = useCase.execute(PIN, "Alex", cookie(1)).participant();

        assertEquals(List.of(), participants.findActiveBySession(oldGame.id()));
        assertEquals(Optional.of(NOW), participants.removedAt(old.id()));
        assertEquals(List.of(new RecordingLiveUpdates.PlayerJoined(old), new RecordingLiveUpdates.PlayerJoined(here),
                new RecordingLiveUpdates.PlayerRemoved(oldGame.id(), old.id())), live.announced());
        assertTrue(useCase.execute(OTHER_PIN, "Alex", Optional.empty()).created());
    }

    @Test
    void aRefusedJoinKeepsTheOldSeat() {
        GameSession oldGame = launch(sessions, OTHER_PIN);
        Participant old = useCase.execute(OTHER_PIN, "Alex", Optional.empty()).participant();
        useCase.execute(PIN, "Bo", Optional.empty());

        assertThrows(JoinRefusedException.class, () -> useCase.execute(PIN, "bo", cookie(1)));

        assertEquals(List.of(old), participants.findActiveBySession(oldGame.id()));
        assertEquals(2, live.announced().size());
    }

    /** They stay in the results with the points they earned, like any player who dropped out. */
    @Test
    void aSeatInAStartedGameStaysWhenItsPlayerJoinsAnother() {
        GameSession oldGame = launch(sessions, OTHER_PIN);
        Participant old = useCase.execute(OTHER_PIN, "Alex", Optional.empty()).participant();
        sessions.changeState(oldGame.id(), SessionState.IN_ROUND);

        Participant here = useCase.execute(PIN, "Alex", cookie(1)).participant();

        assertEquals(List.of(old), participants.findActiveBySession(oldGame.id()));
        assertEquals(List.of(new RecordingLiveUpdates.PlayerJoined(old), new RecordingLiveUpdates.PlayerJoined(here)),
                live.announced());
    }

    /** The seat here is saved by then; an error would keep its cookie from the player. */
    @Test
    void aFailureToFreeTheOldSeatDoesNotFailTheJoin() {
        launch(sessions, OTHER_PIN);
        useCase.execute(OTHER_PIN, "Alex", Optional.empty());
        var brokenDoor = new JoinLobbyGateway() {
            @Override
            public Optional<Lobby> findOpenLobby(JoinCode code) {
                return participants.findOpenLobby(code);
            }

            @Override
            public JoinResult join(JoinCode code, NewParticipant seat) {
                return participants.join(code, seat);
            }

            @Override
            public boolean leaveLobby(long sessionId, long participantId, Instant leftAt) {
                throw new IllegalStateException("The database is away");
            }
        };
        var joining = new JoinSessionUseCase(brokenDoor, participants, tokens,
                new ScriptedAvatarPicker(Avatar.STAR), clock(), live);

        JoinedSeat here = joining.execute(PIN, "Alex", cookie(1));

        assertEquals(Optional.of(token(2)), here.newToken());
        assertEquals(List.of(here.participant()), participants.findActiveBySession(game.id()));
        assertEquals(new RecordingLiveUpdates.PlayerJoined(here.participant()), live.announced().getLast());
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "garbage", "0000000000000000000000000000000000000000099" })
    void aBrokenOrUnknownCookieJoinsAsANewPlayer(String cookie) {
        JoinedSeat joined = useCase.execute(PIN, "Alex", Optional.of(cookie));

        assertTrue(joined.created());
    }

    @Test
    void aTakenNicknameIsRefusedIgnoringCase() {
        useCase.execute(PIN, "Alex", Optional.empty());

        var error = assertThrows(JoinRefusedException.class, () -> useCase.execute(PIN, "aLEX", Optional.empty()));

        assertEquals("Someone in this game already has that nickname. Try another one.", error.getMessage());
        assertEquals(Optional.of("nickname"), error.field());
        assertEquals(1, participants.everyone().size());
    }

    @Test
    void aStartedGameRefusesNewPlayers() {
        sessions.changeState(game.id(), SessionState.IN_ROUND);

        var error = assertThrows(JoinRefusedException.class, () -> useCase.execute(PIN, "Alex", Optional.empty()));

        assertEquals(JoinRefusal.ALREADY_STARTED, error.reason());
        assertEquals(List.of(), participants.everyone());
    }

    @Test
    void theThirtyFirstPlayerIsRefused() {
        for (int n = 1; n <= Lobby.CAPACITY; n++) {
            useCase.execute(PIN, "Player " + n, Optional.empty());
        }

        var error = assertThrows(JoinRefusedException.class, () -> useCase.execute(PIN, "Late", Optional.empty()));

        assertEquals("This game is full. It already has 30 players.", error.getMessage());
        assertEquals(Lobby.CAPACITY, participants.everyone().size());
    }

    @Test
    void anUnknownPinFindsNoGame() {
        var error = assertThrows(OpenSessionNotFoundException.class,
                () -> useCase.execute(OTHER_PIN, "Alex", Optional.empty()));

        assertEquals("No open game with this PIN. Check the PIN on the screen.", error.getMessage());
    }

    @Test
    void aFinishedGameFindsNoGameEvenForItsOwnPlayer() {
        useCase.execute(PIN, "Alex", Optional.empty());
        sessions.changeState(game.id(), SessionState.FINISHED);

        assertThrows(OpenSessionNotFoundException.class, () -> useCase.execute(PIN, "Alex", cookie(1)));
    }

    @Test
    void aBadPinAsksForThePinBeforeAnythingElse() {
        var error = assertThrows(InvalidPlayerInputException.class, () -> useCase.execute("12", "", cookie(1)));

        assertEquals("Enter the 6-digit game PIN.", error.getMessage());
    }

    @Test
    void anEmptyNicknameAsksForOne() {
        var error = assertThrows(InvalidPlayerInputException.class, () -> useCase.execute(PIN, " ", Optional.empty()));

        assertEquals("Enter a nickname.", error.getMessage());
        assertEquals(0, tokens.draws());
    }

    @Test
    void rejectsMissingDependencies() {
        var avatars = new ScriptedAvatarPicker();
        assertThrows(IllegalArgumentException.class,
                () -> new JoinSessionUseCase(null, participants, tokens, avatars, clock(), live));
        assertThrows(IllegalArgumentException.class,
                () -> new JoinSessionUseCase(participants, null, tokens, avatars, clock(), live));
        assertThrows(IllegalArgumentException.class,
                () -> new JoinSessionUseCase(participants, participants, null, avatars, clock(), live));
        assertThrows(IllegalArgumentException.class,
                () -> new JoinSessionUseCase(participants, participants, tokens, null, clock(), live));
        assertThrows(IllegalArgumentException.class,
                () -> new JoinSessionUseCase(participants, participants, tokens, avatars, null, live));
        assertThrows(IllegalArgumentException.class,
                () -> new JoinSessionUseCase(participants, participants, tokens, avatars, clock(), null));
    }
}
