package io.github.cellul4r.max_flow_racer.livesession.application.gateway.player;

import java.time.Instant;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.domain.game.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Lobby;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.NewParticipant;

/** The door of a game: whether it is open, joining it, and leaving it again. */
public interface JoinLobbyGateway {

    /** The lobby of the unfinished session using the code; empty when there is none. A plain read. */
    Optional<Lobby> findOpenLobby(JoinCode code);

    /**
     * Joins the player in one step: locks the unfinished session using the
     * code, asks {@link Lobby#refusalFor} with its active players, and saves
     * the seat only when there is no refusal. Two players racing for the last
     * place can therefore never both get in.
     */
    JoinResult join(JoinCode code, NewParticipant seat);

    /**
     * Frees an active player's place and nickname because they left at the
     * given time, only while the game is still in LOBBY; true when it did.
     * Once the first round has started they stay, so the results keep them.
     * Locks the game first, so leaving and that start take turns.
     */
    boolean leaveLobby(long sessionId, long participantId, Instant leftAt);
}
