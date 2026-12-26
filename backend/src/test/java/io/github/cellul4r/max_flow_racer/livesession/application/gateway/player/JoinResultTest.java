package io.github.cellul4r.max_flow_racer.livesession.application.gateway.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import io.github.cellul4r.max_flow_racer.livesession.application.error.player.JoinRefusedException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.OpenSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.JoinRefusal;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Nickname;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;

/**
 * Each join outcome knows what it means, so the use case needs no switch: a
 * new outcome is a new record with its own behaviour.
 */
class JoinResultTest {
    private static final Participant ALEX =
            new Participant(1, 8, Nickname.of("Alex"), Avatar.STAR, Instant.parse("2026-12-06T09:00:00Z"));

    @Test
    void aJoinedResultGivesItsParticipant() {
        assertEquals(ALEX, new JoinResult.Joined(ALEX).participantOrThrow());
    }

    @ParameterizedTest
    @EnumSource(JoinRefusal.class)
    void aRefusedResultThrowsItsReason(JoinRefusal reason) {
        var refused = new JoinResult.Refused(reason);

        var error = assertThrows(JoinRefusedException.class, refused::participantOrThrow);

        assertEquals(reason, error.reason());
    }

    @Test
    void noOpenSessionThrowsThatNoGameIsOpen() {
        var none = new JoinResult.NoOpenSession();

        assertThrows(OpenSessionNotFoundException.class, none::participantOrThrow);
    }

    @Test
    void outcomesRefuseMissingValues() {
        assertThrows(IllegalArgumentException.class, () -> new JoinResult.Joined(null));
        assertThrows(IllegalArgumentException.class, () -> new JoinResult.Refused(null));
    }
}
