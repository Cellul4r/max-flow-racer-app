package io.github.cellul4r.max_flow_racer.livesession.application.support;

import io.github.cellul4r.max_flow_racer.livesession.domain.player.SeatToken;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.SeatTokenGenerator;

/** Hands out {@code LobbyUseCaseFixtures.token(1)}, {@code token(2)}, ... so tests know each seat cookie. */
public final class ScriptedSeatTokenGenerator implements SeatTokenGenerator {
    private int draws;

    public int draws() {
        return draws;
    }

    @Override
    public SeatToken next() {
        draws++;
        return LobbyUseCaseFixtures.token(draws);
    }
}
