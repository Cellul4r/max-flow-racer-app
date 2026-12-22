package io.github.cellul4r.max_flow_racer.livesession.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;

/**
 * The one rule for who may join: only in LOBBY (FR-037), at most 25 racers for
 * now (FR-032's target is 100), and a nickname no active player has, ignoring
 * case.
 */
class LobbyTest {
    private static final long SESSION = 8;

    @Test
    void theCurrentCapacityIs25Racers() {
        assertEquals(25, Lobby.CAPACITY);
    }

    @Test
    void anEmptyLobbyLetsAnyoneJoin() {
        var lobby = new Lobby(SESSION, SessionState.LOBBY, List.of());

        // empty lobby has no refusal for anyone, and no refusal for a specific nickname
        assertEquals(Optional.empty(), lobby.refusal());
        assertEquals(Optional.empty(), lobby.refusalFor(Nickname.of("Alex")));
    }

    @ParameterizedTest
    @EnumSource(value = SessionState.class, names = "LOBBY", mode = EnumSource.Mode.EXCLUDE)
    void nobodyJoinsOnceTheGameHasStarted(SessionState state) {
        var lobby = new Lobby(SESSION, state, List.of());

        // lobby state other than LOBBY, nobody may join
        assertEquals(Optional.of(JoinRefusal.ALREADY_STARTED), lobby.refusal());
        assertEquals(Optional.of(JoinRefusal.ALREADY_STARTED), lobby.refusalFor(Nickname.of("Alex")));
    }

    @Test
    void the25thPlayerMayJoin() {
        var lobby = new Lobby(SESSION, SessionState.LOBBY, players(24));

        // the 25th player is allowed to join
        assertEquals(Optional.empty(), lobby.refusalFor(Nickname.of("Alex")));
    }

    @ParameterizedTest
    @ValueSource(ints = { 25, 26 })
    void aFullLobbyRefusesTheNextPlayer(int count) {
        var lobby = new Lobby(SESSION, SessionState.LOBBY, players(count));

        // for the lobby no more players may join after 25 players
        assertEquals(Optional.of(JoinRefusal.FULL), lobby.refusal());
        assertEquals(Optional.of(JoinRefusal.FULL), lobby.refusalFor(Nickname.of("Alex")));
    }

    @ParameterizedTest
    @ValueSource(strings = { "Alex", "alex", "ALEX", " aLeX " })
    void aNicknameAnActivePlayerHasIsTakenIgnoringCase(String name) {
        var lobby = new Lobby(SESSION, SessionState.LOBBY, List.of(Nickname.of("Ben"), Nickname.of("Alex")));

        // no duplicates nicknames
        assertEquals(Optional.of(JoinRefusal.NICKNAME_TAKEN), lobby.refusalFor(Nickname.of(name)));
    }

    @Test
    void aStartedGameIsReportedBeforeAFullOne() {
        var lobby = new Lobby(SESSION, SessionState.IN_ROUND, players(25));

        // for the lobby, the game having started is reported before the lobby being full
        assertEquals(Optional.of(JoinRefusal.ALREADY_STARTED), lobby.refusalFor(Nickname.of("Player 1")));
    }

    @Test
    void aFullLobbyIsReportedBeforeATakenNickname() {
        var lobby = new Lobby(SESSION, SessionState.LOBBY, players(25));

        // for the lobby, the lobby being full is reported before a nickname being taken
        assertEquals(Optional.of(JoinRefusal.FULL), lobby.refusalFor(Nickname.of("Player 1")));
    }

    @Test
    void eachRefusalHasAPlayerFacingSentence() {
        // the frontend shows these sentences as they are
        assertEquals("This game has already started, so new players can't join.",
                JoinRefusal.ALREADY_STARTED.message());
        assertEquals("This game is full. It already has 25 players.", JoinRefusal.FULL.message());
        assertEquals("Someone in this game already has that nickname. Try another one.",
                JoinRefusal.NICKNAME_TAKEN.message());
    }

    @Test
    void eachRefusalNamesTheInputItIsAbout() {
        // the frontend puts the sentence under this input
        assertEquals("joinCode", JoinRefusal.ALREADY_STARTED.field());
        assertEquals("joinCode", JoinRefusal.FULL.field());
        assertEquals("nickname", JoinRefusal.NICKNAME_TAKEN.field());
    }

    @Test
    void keepsItsOwnCopyOfTheNicknames() {
        var names = new ArrayList<>(players(24));
        var lobby = new Lobby(SESSION, SessionState.LOBBY, names);

        names.add(Nickname.of("Late"));

        assertEquals(24, lobby.activeNicknames().size());
        assertThrows(UnsupportedOperationException.class, () -> lobby.activeNicknames().add(Nickname.of("X")));
    }

    @Test
    void rejectsInvalidValues() {
        assertThrows(IllegalArgumentException.class, () -> new Lobby(0, SessionState.LOBBY, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Lobby(SESSION, null, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Lobby(SESSION, SessionState.LOBBY, null));
        var withNull = new ArrayList<Nickname>();
        withNull.add(null);
        assertThrows(IllegalArgumentException.class, () -> new Lobby(SESSION, SessionState.LOBBY, withNull));
        var lobby = new Lobby(SESSION, SessionState.LOBBY, List.of());
        assertThrows(IllegalArgumentException.class, () -> lobby.refusalFor(null));
    }

    /** "Player 1" .. "Player n". */
    private static List<Nickname> players(int count) {
        return IntStream.rangeClosed(1, count).mapToObj(n -> Nickname.of("Player " + n)).toList();
    }
}
