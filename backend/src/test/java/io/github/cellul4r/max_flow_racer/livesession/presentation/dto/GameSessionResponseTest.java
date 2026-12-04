package io.github.cellul4r.max_flow_racer.livesession.presentation.dto;

import static io.github.cellul4r.max_flow_racer.livesession.presentation.LiveSessionPresentationFixtures.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.OptionalLong;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.livesession.domain.RoundState;
import io.github.cellul4r.max_flow_racer.livesession.domain.SessionState;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.Difficulty;

class GameSessionResponseTest {

    @Test
    void copiesEveryFieldAndKeepsTheJoinCodeAsText() {
        var response = GameSessionResponse.from(session(9, OptionalLong.of(5)));

        assertEquals(new GameSessionResponse(9, "012345", SessionState.LOBBY, 5L, "Friday race",
                "Two rounds before lunch", Difficulty.MEDIUM, GameMode.CHALLENGE, true, false, LAUNCHED,
                List.of(new SessionRoundResponse(1, 41, 5, RoundState.PENDING),
                        new SessionRoundResponse(2, 42, 10, RoundState.PENDING))),
                response);
    }

    @Test
    void aDeletedSourceConfigurationBecomesNull() {
        assertNull(GameSessionResponse.from(session(9, OptionalLong.empty())).sourceConfigurationId());
    }
}
