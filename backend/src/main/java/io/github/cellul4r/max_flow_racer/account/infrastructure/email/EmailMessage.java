package io.github.cellul4r.max_flow_racer.account.infrastructure.email;

import io.github.cellul4r.max_flow_racer.account.domain.Email;

/**
 * One email, as plain text. The name says in the log which kind it is.
 * {@link #toString()} hides the rest, because the text can hold a secret link.
 */
public record EmailMessage(String name, Email to, String subject, String text) {
    @Override
    public String toString() {
        return "EmailMessage[name=" + name + "]";
    }
}
