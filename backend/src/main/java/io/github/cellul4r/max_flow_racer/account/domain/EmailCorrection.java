package io.github.cellul4r.max_flow_racer.account.domain;

/** How correcting an account's email ended. Only the first one changed anything. */
public enum EmailCorrection {
    CORRECTED,
    EMAIL_TAKEN,
    ALREADY_CONFIRMED,
    TOO_MANY_LINKS
}
