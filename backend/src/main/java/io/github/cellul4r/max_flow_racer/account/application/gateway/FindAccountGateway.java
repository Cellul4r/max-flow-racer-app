package io.github.cellul4r.max_flow_racer.account.application.gateway;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.account.domain.Account;

/** Finds a saved account. */
public interface FindAccountGateway {

    /** The account with this ID, or empty when there is none. */
    Optional<Account> findById(long id);
}
