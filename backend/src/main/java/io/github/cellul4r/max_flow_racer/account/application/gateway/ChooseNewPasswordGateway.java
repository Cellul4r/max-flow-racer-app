package io.github.cellul4r.max_flow_racer.account.application.gateway;

import java.time.Instant;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.LinkTokenDigest;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;

/** Changes the password of someone who opened a link instead of typing the old one. */
public interface ChooseNewPasswordGateway {
    /** Whether this link can be used now, to refuse a wrong one before the slow hashing. */
    boolean canChoosePassword(LinkTokenDigest link, Instant now);

    /**
     * Uses the link up, saves the new hash, ends every login and every other
     * link of the account, and confirms its email, because the link was sent
     * there: all or nothing. An account that had no password gets its first
     * one. Returns the account, or empty when the link doesn't work any more,
     * also when it is used twice at the same moment.
     */
    Optional<Account> choosePassword(LinkTokenDigest link, PasswordHash next, Instant now);
}
