package io.github.cellul4r.max_flow_racer.livesession.application.player;

import io.github.cellul4r.max_flow_racer.livesession.application.error.player.JoinRefusedException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.OpenSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.JoinLobbyGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Lobby;

/**
 * FR-003 step 1: checks the PIN before the player is asked for a nickname.
 * It passes only when an unfinished game uses the PIN and still lets new
 * players in.
 */
public final class CheckJoinCodeUseCase {
    private final JoinLobbyGateway lobbies;

    public CheckJoinCodeUseCase(JoinLobbyGateway lobbies) {
        if (lobbies == null) {
            throw new IllegalArgumentException("Check join code dependencies must not be null");
        }
        this.lobbies = lobbies;
    }

    public void execute(String joinCode) {
        JoinCode code = PlayerInputs.joinCode(joinCode);
        Lobby lobby = lobbies.findOpenLobby(code).orElseThrow(OpenSessionNotFoundException::new);
        lobby.refusal().ifPresent(reason -> {
            throw new JoinRefusedException(reason);
        });
    }
}
