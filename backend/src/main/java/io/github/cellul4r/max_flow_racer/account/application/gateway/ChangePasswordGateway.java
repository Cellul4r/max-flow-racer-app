package io.github.cellul4r.max_flow_racer.account.application.gateway;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordLogin;

/** Finds and changes the password of an account. */
public interface ChangePasswordGateway {

    /** The account with this ID and the hash of its password, or empty when it has no password. */
    Optional<PasswordLogin> findByAccountId(long accountId);

    /**
     * Saves the new hash, ends every login of the account, on every device,
     * and every open link that was sent by email: all or nothing. Returns
     * false, changing nothing, when the saved hash is no longer the current
     * one, because the password was changed in the meantime.
     */
    boolean changeAndEndLogins(long accountId, PasswordHash current, PasswordHash next);
}
