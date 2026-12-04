package io.github.cellul4r.max_flow_racer.livesession.domain;

import static io.github.cellul4r.max_flow_racer.livesession.domain.LiveSessionDomainFixtures.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.OptionalLong;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameSettings;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundSchedule;

/** Technical integrity of a saved session snapshot. */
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
