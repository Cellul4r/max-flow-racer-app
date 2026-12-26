package io.github.cellul4r.max_flow_racer.account.application;

import java.time.Clock;
import java.util.Optional;
import java.util.random.RandomGenerator;

import io.github.cellul4r.max_flow_racer.account.application.gateway.CreateEmailLinkGateway;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.LinkPurpose;
import io.github.cellul4r.max_flow_racer.account.domain.LinkToken;
import io.github.cellul4r.max_flow_racer.account.domain.NewEmailLink;

/** Makes the links that are sent by email. */
public final class EmailLinks {
    private final CreateEmailLinkGateway links;
    private final RandomGenerator random;
    private final Clock clock;

    public EmailLinks(CreateEmailLinkGateway links, RandomGenerator random, Clock clock) {
        if (links == null || random == null || clock == null) {
            throw new IllegalArgumentException("Email link dependencies must not be null");
        }
        this.links = links;
        this.random = random;
        this.clock = clock;
    }

    /** A new link for this account, which replaces the older one, or empty when it already got too many. */
    Optional<LinkToken> create(Account account, LinkPurpose purpose) {
        LinkToken token = LinkToken.random(random);
        var link = new NewEmailLink(account.id(), account.email(), purpose, token.digest(), clock.instant());
        return links.createIfAllowed(link) ? Optional.of(token) : Optional.empty();
    }
}
