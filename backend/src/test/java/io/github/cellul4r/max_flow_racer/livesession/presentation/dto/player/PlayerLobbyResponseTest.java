package io.github.cellul4r.max_flow_racer.livesession.presentation.dto.player;

import static io.github.cellul4r.max_flow_racer.livesession.presentation.LiveSessionPresentationFixtures.SERVER_TIME;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.PlayerSeat;
import io.github.cellul4r.max_flow_racer.livesession.application.player.PlayerLobby;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.HostAbsence;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Nickname;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;

/** LS-7f: what a page opened late tells a player about their host, matching what HOST_AWAY told the others. */
class PlayerLobbyResponseTest {
    private static final Participant ALEX = new Participant(3, 9, new Nickname("Alex"), Avatar.STAR, SERVER_TIME);

    @Test
    void theGraceStaysSilent() {
        var response = view(SessionState.LOBBY, HostAbsence.since(SERVER_TIME.minusSeconds(119)), Optional.empty());

        assertNull(response.hostAwaySince());
        assertNull(response.closesAt());
        assertNull(response.endReason());
    }

    @Test
    void afterTwoMinutesThePlayerSeesSinceWhenAndWhenTheGameCloses() {
        Instant left = SERVER_TIME.minusSeconds(120);

        var response = view(SessionState.BETWEEN_ROUNDS, HostAbsence.since(left), Optional.empty());

        assertEquals(left, response.hostAwaySince());
        assertEquals(left.plusSeconds(7 * 60), response.closesAt());
        assertNull(response.endReason());
    }

    @Test
    void aFinishedGameSaysWhyItEndedAndWaitsForNobody() {
        var response = view(SessionState.FINISHED, HostAbsence.since(SERVER_TIME.minusSeconds(420)),
                Optional.of(GameEndReason.HOST_LEFT));

        assertNull(response.hostAwaySince());
        assertNull(response.closesAt());
        assertEquals(GameEndReason.HOST_LEFT, response.endReason());
    }

    private static PlayerLobbyResponse view(SessionState state, HostAbsence absence,
            Optional<GameEndReason> endReason) {
        var seat = new PlayerSeat(ALEX, "Friday race", state, List.of(), absence, endReason);
        return PlayerLobbyResponse.from(new PlayerLobby(seat, List.of(ALEX)), SERVER_TIME);
    }
}
