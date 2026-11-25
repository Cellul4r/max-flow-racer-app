package io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway;

/** Owner-scoped deletion of configurations. */
public interface DeleteGameConfigurationGateway {

    /**
     * Deletes the owner's configuration and its rounds; returns false for missing
     * or unowned ones.
     */
    boolean deleteByIdAndOwnerId(long id, long ownerId);
}
