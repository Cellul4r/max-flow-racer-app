package io.github.cellul4r.max_flow_racer.account.application.gateway;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.account.domain.EmailCorrection;
import io.github.cellul4r.max_flow_racer.account.domain.NewEmailLink;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordLogin;

/** Finds an account and corrects its mistyped email. */
public interface CorrectEmailGateway {
    /** The account with this ID and the hash of its password, or empty when it has no password. */
    Optional<PasswordLogin> findByAccountId(long accountId);

    /**
     * Gives the account the email that the link is for, ends its earlier
     * links, because they went to the wrong address, and saves this one: all
     * or nothing.
     */
    EmailCorrection correctEmail(NewEmailLink link);
}
