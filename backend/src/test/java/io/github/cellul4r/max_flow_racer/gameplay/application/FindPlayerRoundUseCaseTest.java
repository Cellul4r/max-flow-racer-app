package io.github.cellul4r.max_flow_racer.gameplay.application;

import static io.github.cellul4r.max_flow_racer.gameplay.application.AttemptUseCaseFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.gameplay.application.exception.InvalidAttemptRequestException;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.NotInGameException;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.UnknownRoundException;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.AttemptKey;

/**
 * The seat cookie and the URL's round number become the player's own attempt
 * key; a client never names a participant (NFR-020, NFR-025).
 */
class FindPlayerRoundUseCaseTest {
    private static final String SEAT = "seat-of-player-7";
    private static final int ROUND_NUMBER = 2;

    private final InMemoryPlayerRounds players = new InMemoryPlayerRounds()
            .seat(SEAT, PARTICIPANT)
            .round(PARTICIPANT, ROUND_NUMBER, ROUND);
    private final FindPlayerRoundUseCase useCase = new FindPlayerRoundUseCase(players);

    @Test
    void findsTheAttemptKeyOfTheSeatedPlayersRound() {
        assertEquals(new AttemptKey(ROUND, PARTICIPANT), useCase.execute(Optional.of(SEAT), ROUND_NUMBER));
    }

    @Test
    void refusesAMissingOrUnknownSeat() {
        var noCookie = assertThrows(NotInGameException.class, () -> useCase.execute(Optional.empty(), ROUND_NUMBER));
        var unknown = assertThrows(NotInGameException.class,
                () -> useCase.execute(Optional.of("someone-else"), ROUND_NUMBER));

        assertEquals("You're not in this game. Enter the game PIN to join.", noCookie.getMessage());
        assertEquals(noCookie.getMessage(), unknown.getMessage());
        assertEquals(0, players.roundLookups(), "no round is looked up for a stranger");
    }

    @Test
    void checksTheSeatBeforeTheRoundNumber() {
        assertThrows(NotInGameException.class, () -> useCase.execute(Optional.empty(), 0));
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, -1, Integer.MIN_VALUE })
    void rejectsARoundNumberBelowOne(int roundNumber) {
        var exception = assertThrows(InvalidAttemptRequestException.class,
                () -> useCase.execute(Optional.of(SEAT), roundNumber));

        assertEquals("Round number must be positive", exception.getMessage());
        assertEquals(0, players.roundLookups());
    }

    @Test
    void refusesARoundTheGameDoesNotHave() {
        var exception = assertThrows(UnknownRoundException.class, () -> useCase.execute(Optional.of(SEAT), 9));

        assertEquals("This game has no round with that number.", exception.getMessage());
    }

    @Test
    void rejectsMissingInput() {
        assertThrows(IllegalArgumentException.class, () -> new FindPlayerRoundUseCase(null));
        assertThrows(IllegalArgumentException.class, () -> useCase.execute(null, ROUND_NUMBER));
    }
}
