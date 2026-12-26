package io.github.cellul4r.max_flow_racer.account.application.gateway;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.account.domain.AccountDetails;

/** Looks up an account together with the ways its owner can log in. */
public interface FindAccountDetailsGateway {
    /** Returns the account with this ID and whether it has a password, or empty when there is none. */
    Optional<AccountDetails> findDetails(long accountId);
}
