package io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway;

/**
 * The single repository of the GameConfiguration aggregate. It combines the
 * role interfaces so one adapter implements the whole persistence contract,
 * while each use case depends only on the role it calls (interface
 * segregation).
 *
 * <p>Shared contract for every implementation:
 * <ul>
 * <li>Each write runs in one adapter-owned transaction covering the
 * configuration, its rounds, and all new problems, even when these use
 * separate JPA repositories. A failed write or rejected update leaves all
 * participating rows unchanged.</li>
 * <li>Existing problem snapshots are never modified.</li>
 * <li>The adapter assigns unique positive IDs to new configurations and
 * problems during persistence and returns the saved domain snapshot with
 * those IDs. Failed writes may consume generated IDs and leave gaps. No ID
 * allocation is exposed to callers.</li>
 * </ul>
 */
public interface GameConfigurationRepository extends LoadGameConfigurationGateway,
        CreateGameConfigurationGateway, UpdateGameConfigurationGateway, DeleteGameConfigurationGateway {
}
