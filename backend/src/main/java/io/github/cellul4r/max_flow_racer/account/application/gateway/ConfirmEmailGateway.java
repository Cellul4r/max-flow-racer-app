package io.github.cellul4r.max_flow_racer.account.application.gateway;

import java.time.Instant;

import io.github.cellul4r.max_flow_racer.account.domain.LinkTokenDigest;

/** Remembers that an email belongs to its account's owner. */
public interface ConfirmEmailGateway {
    /**
     * Confirms the email that this link was sent to. The link goes on working
     * until its time is over, so opening it twice does no harm. Returns false,
     * changing nothing, when it doesn't work any more or never did.
     */
    boolean confirmEmail(LinkTokenDigest link, Instant now);
}
