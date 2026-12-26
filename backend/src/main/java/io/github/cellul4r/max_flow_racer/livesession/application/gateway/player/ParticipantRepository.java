package io.github.cellul4r.max_flow_racer.livesession.application.gateway.player;

/**
 * The single repository of players' seats. It combines the role interfaces
 * so one adapter implements the whole persistence contract, while each use
 * case depends only on the role it calls.
 *
 * <p>Shared contract for every implementation:
 * <ul>
 * <li>{@code join} is atomic: the lobby rule and the save happen under one
 * lock on the session, so two players can never both take the last place or
 * the same nickname.</li>
 * <li>Removed seats are never returned. Removing a player frees their place
 * and their nickname, and their seat cookie stops working.</li>
 * <li>Seat token digests are unique; the raw token is never stored.</li>
 * <li>The adapter assigns unique positive participant IDs.</li>
 * </ul>
 */
public interface ParticipantRepository extends JoinLobbyGateway, PlayerSeatGateway, LobbyPlayersGateway {
}
