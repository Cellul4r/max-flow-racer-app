package io.github.cellul4r.max_flow_racer.account.application;

import java.time.Clock;

import io.github.cellul4r.max_flow_racer.account.application.error.LinkNotWorkingException;
import io.github.cellul4r.max_flow_racer.account.application.gateway.ConfirmEmailGateway;
import io.github.cellul4r.max_flow_racer.account.domain.LinkToken;

/**
 * Someone opened the link in the email and says that the address is theirs
 * (HOST-AUTH HA-6). They need no login, because the link is the proof.
 */
public final class ConfirmEmailUseCase {
    private final ConfirmEmailGateway links;
    private final Clock clock;

    public ConfirmEmailUseCase(ConfirmEmailGateway links, Clock clock) {
        if (links == null || clock == null) {
            throw new IllegalArgumentException("Confirm email dependencies must not be null");
        }
        this.links = links;
        this.clock = clock;
    }

    /**
     * Confirms the email. Doing it again with the same link changes nothing.
     *
     * @throws LinkNotWorkingException when the link was replaced or is too old
     */
    public void execute(String link) {
        boolean confirmed = LinkToken.read(link)
                .filter(token -> links.confirmEmail(token.digest(), clock.instant())).isPresent();
        if (!confirmed) {
            throw new LinkNotWorkingException();
        }
    }
}
