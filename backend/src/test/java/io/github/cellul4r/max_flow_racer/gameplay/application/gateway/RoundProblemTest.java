package io.github.cellul4r.max_flow_racer.gameplay.application.gateway;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.network;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;

/** What a round gives a new attempt: the graph to solve and the mode that checks the moves. */
class RoundProblemTest {

    @Test
    void holdsTheRoundsGraphAndMode() {
        var round = new RoundProblem(network(), GameMode.GUIDED);

        assertEquals(network(), round.network());
        assertEquals(GameMode.GUIDED, round.mode());
    }

    @Test
    void rejectsAMissingGraphOrMode() {
        assertThrows(IllegalArgumentException.class, () -> new RoundProblem(null, GameMode.GUIDED));
        assertThrows(IllegalArgumentException.class, () -> new RoundProblem(network(), null));
    }
}
