package io.github.cellul4r.max_flow_racer.account.application.gateway;

import io.github.cellul4r.max_flow_racer.account.domain.NewEmailLink;

/** Saves the links that are sent by email. */
public interface CreateEmailLinkGateway {
    /**
     * Saves the link and ends the earlier one of the same purpose. Returns
     * false, changing nothing, when the account already got
     * {@value NewEmailLink#MOST_PER_HOUR} of this purpose in the last hour,
     * also when several ask at the same moment, or when the account no longer
     * has the email that the link would go to.
     */
    boolean createIfAllowed(NewEmailLink link);
}
