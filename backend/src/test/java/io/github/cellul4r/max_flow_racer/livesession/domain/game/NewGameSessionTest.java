package io.github.cellul4r.max_flow_racer.livesession.domain.game;

import static io.github.cellul4r.max_flow_racer.livesession.domain.LiveSessionDomainFixtures.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameSettings;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundSchedule;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;

/** FR-016, FR-018: launching freezes a copy of a saved configuration. */
class NewGameSessionTest {

    @ParameterizedTest
    @ValueSource(ints = { 1, 3 })
    void launchingCopiesEverySettingAndRoundWithEveryRoundPending(int count) {
        NewGameSession session = NewGameSession.launch(configuration(count), CODE, NOW);

        // GameSession with create pending rounds should match the expected
        // NewGameSession
        assertEquals(new NewGameSession(HOST, CONFIGURATION, CODE, SETTINGS, NOW, pendingRounds(count)), session);
    }

    @Test
    void theCopiedRoundsCannotBeChanged() {
        NewGameSession session = NewGameSession.launch(configuration(2), CODE, NOW);

        // The copied rounds should be immutable
        assertThrows(UnsupportedOperationException.class, () -> session.schedule().rounds().clear());
    }

    @Test
    void savingGivesTheSessionItsIdAndPutsItInTheLobby() {
        NewGameSession session = NewGameSession.launch(configuration(2), CODE, NOW);

        assertEquals(new GameSession(7, HOST, OptionalLong.of(CONFIGURATION), CODE, SETTINGS, SessionState.LOBBY,
                NOW, pendingRounds(2), HostAbsence.since(NOW), Optional.empty()), session.withId(7));
    }

    /** A host who never opens the game's live page never leaves it either, so the launch starts their absence. */
    @Test
    void theHostIsAwayFromTheLaunchUntilTheyFirstWatchTheGame() {
        NewGameSession session = NewGameSession.launch(configuration(2), CODE, NOW);

        assertEquals(HostAbsence.since(NOW), session.withId(7).hostAbsence());
        assertEquals(HostAbsence.none(), session.withId(7).hostReturned().hostAbsence());
    }

    @Test
    void aSavedSessionNeedsAPositiveId() {
        NewGameSession session = NewGameSession.launch(configuration(1), CODE, NOW);

        assertThrows(IllegalArgumentException.class, () -> session.withId(0));
    }

    @Test
    void launchingNeedsAConfigurationACodeAndATime() {
        // NewGameSession.launch should require a configuration, a code, and a time i.e.
        // no nulls values
        assertThrows(IllegalArgumentException.class, () -> NewGameSession.launch(null, CODE, NOW));
        assertThrows(IllegalArgumentException.class, () -> NewGameSession.launch(configuration(1), null, NOW));
        assertThrows(IllegalArgumentException.class, () -> NewGameSession.launch(configuration(1), CODE, null));
    }

    @ParameterizedTest
    @MethodSource("brokenSessions")
    void rejectsBrokenValues(Consumer<Input> breakIt) {
        var input = new Input();
        breakIt.accept(input);

        assertThrows(IllegalArgumentException.class, input::build);
    }

    static Stream<Consumer<Input>> brokenSessions() {
        return Stream.of(
                input -> input.hostId = 0,
                input -> input.hostId = -1,
                input -> input.sourceConfigurationId = 0,
                input -> input.sourceConfigurationId = -1,
                input -> input.joinCode = null,
                input -> input.settings = null,
                input -> input.launchedAt = null,
                input -> input.schedule = null);
    }

    private static final class Input {
        long hostId = HOST;
        long sourceConfigurationId = CONFIGURATION;
        JoinCode joinCode = CODE;
        GameSettings settings = SETTINGS;
        Instant launchedAt = NOW;
        RoundSchedule<SessionRound> schedule = pendingRounds(1);

        NewGameSession build() {
            return new NewGameSession(hostId, sourceConfigurationId, joinCode, settings, launchedAt, schedule);
        }
    }
}
