package io.github.cellul4r.max_flow_racer.account.application;

import io.github.cellul4r.max_flow_racer.account.application.error.NotLoggedInException;
import io.github.cellul4r.max_flow_racer.account.application.gateway.FindAccountDetailsGateway;
import io.github.cellul4r.max_flow_racer.account.domain.AccountDetails;

/** Reads the account of someone who is logged in. Their login remembers only the account's ID. */
public final class GetAccountUseCase {
    private final FindAccountDetailsGateway accounts;

    public GetAccountUseCase(FindAccountDetailsGateway accounts) {
        if (accounts == null) {
            throw new IllegalArgumentException("Account gateway must not be null");
        }
        this.accounts = accounts;
    }

    /**
     * Returns the account with this ID, and whether it has a password.
     *
     * @throws NotLoggedInException when it no longer exists: a login without an account is no login
     */
    public AccountDetails execute(long id) {
        return accounts.findDetails(id).orElseThrow(NotLoggedInException::new);
    }
}
