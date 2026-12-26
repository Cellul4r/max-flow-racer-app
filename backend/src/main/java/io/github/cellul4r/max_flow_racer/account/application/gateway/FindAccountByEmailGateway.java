package io.github.cellul4r.max_flow_racer.account.application.gateway;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.Email;

/** Finds an account by its email, however its owner logs in. */
public interface FindAccountByEmailGateway {

    /** The account with this email, or empty when there is none. */
    Optional<Account> findAccountByEmail(Email email);
}
