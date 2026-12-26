package io.github.cellul4r.max_flow_racer.livesession.application.gateway.game;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.AbandonedGamesGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.HostPresenceGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.IdleGamesGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.UnfinishedGamesGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.SkipCountdownGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.StartRoundGateway;

/**
 * The single repository of live sessions. It combines the role interfaces so
 * one adapter implements the whole persistence contract, while each use case
 * depends only on the role it calls.
 *
 * <p>Shared contract for every implementation:
 * <ul>
 * <li>Each write runs in one adapter-owned transaction covering the session
 * and its rounds; a failed write leaves no rows behind.</li>
 * <li>The adapter assigns unique positive session IDs. Failed writes may
 * consume IDs and leave gaps.</li>
 * <li>A join code is free when no unfinished session (any state except
 * FINISHED) holds it; codes of finished sessions are reused.</li>
 * <li>Frozen settings and rounds are never modified, and deleting the source
 * configuration keeps the session with an empty source.</li>
 * </ul>
 */
public interface GameSessionRepository extends CreateGameSessionGateway, LoadGameSessionGateway,
        StartRoundGateway, SkipCountdownGateway, HostPresenceGateway, AbandonedGamesGateway, IdleGamesGateway,
        UnfinishedGamesGateway {
}
