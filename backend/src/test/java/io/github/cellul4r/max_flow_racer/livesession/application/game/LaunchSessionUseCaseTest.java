package io.github.cellul4r.max_flow_racer.livesession.application.game;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.livesession.application.error.game.InvalidSessionRequestException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.JoinCodeUnavailableException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.LaunchConfigurationNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryConfigurations;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryGameSessionRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ScriptedJoinCodeGenerator;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;

/**
 * FR-016, FR-018, FR-029, FR-030: a host launches one of their saved
 * configurations.
 */
class LaunchSessionUseCaseTest {
    private final InMemoryConfigurations configurations = new InMemoryConfigurations();
    private final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();

    @Test
    void launchesALobbySessionThatCopiesTheConfigurationAtTheClockTime() {
        configurations.add(configuration(CONFIGURATION, HOST));
        var codes = new ScriptedJoinCodeGenerator("482915");

        GameSession session = useCase(codes).execute(HOST, CONFIGURATION);

        // check that the session is created with the expected values, and that it is
        // saved
        assertEquals(expectedSession(1, "482915"), session);
        assertEquals(List.of(session), sessions.saved());
        assertEquals(1, codes.draws());
    }

    @Test
    void anotherHostsConfigurationLooksExactlyLikeAMissingOne() {
        configurations.add(configuration(CONFIGURATION, OTHER_HOST));
        var codes = new ScriptedJoinCodeGenerator("482915");
        var useCase = useCase(codes);

        var unowned = assertThrows(LaunchConfigurationNotFoundException.class,
                () -> useCase.execute(HOST, CONFIGURATION));
        var missing = assertThrows(LaunchConfigurationNotFoundException.class, () -> useCase.execute(HOST, 999));

        assertEquals("We couldn't find that game configuration.", unowned.getMessage());
        assertEquals(unowned.getMessage(), missing.getMessage());
        assertEquals(0, codes.draws());
        assertEquals(0, sessions.createCalls());
    }

    @Test
    void drawsAgainWhenAnUnfinishedSessionHoldsTheCode() {
        configurations.add(configuration(CONFIGURATION, HOST));
        sessions.holdCodes("111111");

        GameSession session = useCase(new ScriptedJoinCodeGenerator("111111", "222222"))
                .execute(HOST, CONFIGURATION);

        assertEquals(expectedSession(1, "222222"), session);
        assertEquals(2, sessions.createCalls());
    }

    @Test
    void theFifthDrawStillCounts() {
        configurations.add(configuration(CONFIGURATION, HOST));
        sessions.holdCodes("111111", "222222", "333333", "444444");

        GameSession session = useCase(new ScriptedJoinCodeGenerator("111111", "222222", "333333", "444444",
                "555555")).execute(HOST, CONFIGURATION);

        assertEquals(expectedSession(1, "555555"), session);
    }

    @Test
    void givesUpAfterFiveTakenCodesAndSavesNothing() {
        configurations.add(configuration(CONFIGURATION, HOST));
        sessions.holdCodes("111111", "222222", "333333", "444444", "555555");
        var codes = new ScriptedJoinCodeGenerator("111111", "222222", "333333", "444444", "555555", "666666");

        var exception = assertThrows(JoinCodeUnavailableException.class,
                () -> useCase(codes).execute(HOST, CONFIGURATION));

        assertEquals("We couldn't create a join code. Please try again.", exception.getMessage());
        assertEquals(5, codes.draws(), "the sixth code is never drawn");
        assertEquals(List.of(), sessions.saved());
    }

    @Test
    void launchingTheSameConfigurationTwiceGivesTwoSessions() {
        configurations.add(configuration(CONFIGURATION, HOST));
        var useCase = useCase(new ScriptedJoinCodeGenerator("482915", "013579"));

        GameSession first = useCase.execute(HOST, CONFIGURATION);
        GameSession second = useCase.execute(HOST, CONFIGURATION);

        assertEquals(expectedSession(1, "482915"), first);
        assertEquals(expectedSession(2, "013579"), second);
        assertNotEquals(first.joinCode(), second.joinCode());
    }

    @ParameterizedTest
    @ValueSource(longs = { 0, -1, Long.MIN_VALUE })
    void rejectsInvalidIdsBeforeUsingAnyGateway(long invalidId) {
        var codes = new ScriptedJoinCodeGenerator();
        var useCase = useCase(codes);

        var host = assertThrows(InvalidSessionRequestException.class,
                () -> useCase.execute(invalidId, CONFIGURATION));
        var configuration = assertThrows(InvalidSessionRequestException.class,
                () -> useCase.execute(HOST, invalidId));

        assertEquals("Host ID must be positive", host.getMessage());
        assertEquals("Configuration ID must be positive", configuration.getMessage());
        assertEquals(0, configurations.loads());
        assertEquals(0, codes.draws());
        assertEquals(0, sessions.createCalls());
    }

    @Test
    void rejectsMissingDependencies() {
        var codes = new ScriptedJoinCodeGenerator();

        assertThrows(IllegalArgumentException.class,
                () -> new LaunchSessionUseCase(null, sessions, codes, clock()));
        assertThrows(IllegalArgumentException.class,
                () -> new LaunchSessionUseCase(configurations, null, codes, clock()));
        assertThrows(IllegalArgumentException.class,
                () -> new LaunchSessionUseCase(configurations, sessions, null, clock()));
        assertThrows(IllegalArgumentException.class,
                () -> new LaunchSessionUseCase(configurations, sessions, codes, null));
    }

    private LaunchSessionUseCase useCase(ScriptedJoinCodeGenerator codes) {
        return new LaunchSessionUseCase(configurations, sessions, codes, clock());
    }
}
