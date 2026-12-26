package io.github.cellul4r.max_flow_racer.account.application.gateway;

import java.time.Instant;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.AddedGoogleLogin;
import io.github.cellul4r.max_flow_racer.account.domain.GoogleIdentity;

/** Finds and saves which account a person at Google opens. An account has at most one Google login. */
public interface GoogleLoginGateway {
    /** The account that this person at Google opens, whatever their email is today. */
    Optional<Account> findByGoogleId(String googleId);

    /**
     * Saves a new account without a password for this person, with its email
     * confirmed, and returns it. Returns empty, saving nothing, when the email
     * already has an account, also when two arrive at the same moment.
     */
    Optional<Account> createIfEmailFree(GoogleIdentity person, Instant now);

    /**
     * Lets this person open the account that has their email. Until now nobody
     * had proven that an unconfirmed email is theirs, so such an account loses
     * its password, its logins and its open links, and its email is confirmed:
     * all or nothing. Returns empty, changing nothing, when no account has the
     * email or the account already has a Google login.
     */
    Optional<AddedGoogleLogin> addToAccount(GoogleIdentity person, Instant now);
}
