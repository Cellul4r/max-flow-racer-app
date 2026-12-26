package io.github.cellul4r.max_flow_racer.account.application.gateway;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.NewAccount;

/** Saves newly registered accounts. */
public interface CreateAccountGateway {

    /**
     * Saves the account and its password hash together and returns the account
     * with its new ID. Returns empty, saving nothing, when the email already
     * has an account, also when two registrations arrive at the same moment.
     */
    Optional<Account> createIfEmailFree(NewAccount account);
}
