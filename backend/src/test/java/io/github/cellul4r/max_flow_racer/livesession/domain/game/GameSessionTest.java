package io.github.cellul4r.max_flow_racer.livesession.domain.game;

import static io.github.cellul4r.max_flow_racer.livesession.domain.LiveSessionDomainFixtures.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.List;
import java.util.OptionalLong;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameSettings;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundSchedule;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;

/**
 * Technical integrity of a saved session snapshot, including that its rounds
 * are consistent: they start in order, and a running round exists only while
 * the game is IN_ROUND.
 */
class GameSessionTest {

    @Test
    void exposesTheScheduledRoundsInOrder() {
        var input = new Input();
        input.schedule = pendingRounds(3);
        // Check scheduled rounds are created and ordered correctly
        assertEquals(pendingRounds(3).rounds(), input.build().rounds());
    }

    @Test
    void keepsTheSessionWhenItsSourceConfigurationWasDeleted() {
        var input = new Input();
        input.sourceConfigurationId = OptionalLong.empty();
        // Check that the session keeps the source configuration ID as empty
        assertEquals(OptionalLong.empty(), input.build().sourceConfigurationId());
    }

    @Test
    void acceptsAGameInRoundWhoseRoundsAreAllPending() {
        // How earlier steps' tests stand in for a started game; the round transitions never produce it.
        var input = new Input();
        input.state = SessionState.IN_ROUND;
        input.schedule = pendingRounds(2);

        assertEquals(SessionState.IN_ROUND, input.build().state());
    }

    @Test
    void rejectsARoundStartedBeforeAnEarlierRoundEnded() {
        SessionRound one = SessionRound.pending(1, 41, 5);
        SessionRound two = SessionRound.pending(2, 42, 10);
        Instant later = WHISTLE.plusSeconds(60);
        var input = new Input();
        input.state = SessionState.IN_ROUND;

        // Round 2 started while round 1 still waits.
        input.schedule = new RoundSchedule<>(List.of(one, two.start(WHISTLE)));
        assertThrows(IllegalArgumentException.class, input::build);
        // Two rounds running at once.
        input.schedule = new RoundSchedule<>(List.of(one.start(WHISTLE), two.start(later)));
        assertThrows(IllegalArgumentException.class, input::build);
    }

    @ParameterizedTest
    @EnumSource(value = SessionState.class, names = { "LOBBY", "BETWEEN_ROUNDS", "FINISHED" })
    void rejectsARunningRoundOutsideARound(SessionState state) {
        var input = new Input();
        input.state = state;
        input.schedule = new RoundSchedule<>(List.of(SessionRound.pending(1, 41, 5).start(WHISTLE),
                SessionRound.pending(2, 42, 10)));

        assertThrows(IllegalArgumentException.class, input::build);
    }

    @ParameterizedTest
    @MethodSource("brokenSessions")
    void rejectsBrokenValues(Consumer<Input> breakIt) {
        var input = new Input();
        breakIt.accept(input);

        // Illegal argument in GameSession constructor should throw an exception
        assertThrows(IllegalArgumentException.class, input::build);
    }

    static Stream<Consumer<Input>> brokenSessions() {
        return Stream.of(
                input -> input.id = 0,
                input -> input.id = -1,
                input -> input.hostId = 0,
                input -> input.sourceConfigurationId = null,
                input -> input.sourceConfigurationId = OptionalLong.of(0),
                input -> input.sourceConfigurationId = OptionalLong.of(-1),
                input -> input.joinCode = null,
                input -> input.settings = null,
                input -> input.state = null,
                input -> input.launchedAt = null,
                input -> input.schedule = null);
    }

    private static final class Input {
        long id = 1;
        long hostId = HOST;
        OptionalLong sourceConfigurationId = OptionalLong.of(CONFIGURATION);
        JoinCode joinCode = CODE;
        GameSettings settings = SETTINGS;
        SessionState state = SessionState.LOBBY;
        Instant launchedAt = NOW;
        RoundSchedule<SessionRound> schedule = pendingRounds(1);

        GameSession build() {
            return new GameSession(id, hostId, sourceConfigurationId, joinCode, settings, state, launchedAt,
                    schedule);
        }
    }
}
