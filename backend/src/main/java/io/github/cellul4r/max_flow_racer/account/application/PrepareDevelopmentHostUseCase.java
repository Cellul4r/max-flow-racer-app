package io.github.cellul4r.max_flow_racer.account.application;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import io.github.cellul4r.max_flow_racer.account.application.gateway.DevelopmentAccountGateway;

/**
 * Gives the host of a development backend an account the first time they send
 * a request, because a saved game needs an owner and host 1 never registered.
 * On a server where the shortcut is off, nothing calls it.
 */
public final class PrepareDevelopmentHostUseCase {
    private final DevelopmentAccountGateway accounts;
    private final Set<Long> prepared = ConcurrentHashMap.newKeySet();

    public PrepareDevelopmentHostUseCase(DevelopmentAccountGateway accounts) {
        if (accounts == null) {
            throw new IllegalArgumentException("Development account gateway must not be null");
        }
        this.accounts = accounts;
    }

    public void execute(long accountId) {
        if (prepared.contains(accountId)) {
            return;
        }
        accounts.createIfMissing(accountId);
        prepared.add(accountId);
    }
}
