package io.github.cellul4r.max_flow_racer.account.application;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.account.application.error.InvalidEmailException;
import io.github.cellul4r.max_flow_racer.account.application.gateway.AccountEmailsGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.BackgroundWork;
import io.github.cellul4r.max_flow_racer.account.application.gateway.FindAccountByEmailGateway;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.LinkPurpose;
import io.github.cellul4r.max_flow_racer.account.domain.LinkToken;

/**
 * "Forgot password?" (HOST-AUTH HA-6): sends a link to choose a new one. The
 * answer is the same, and as fast, whether or not the email has an account,
 * because even looking for the account happens in the background. Someone who
 * always came with Google gets their first password this way.
 */
public final class RequestNewPasswordUseCase {
    private final FindAccountByEmailGateway accounts;
    private final EmailLinks links;
    private final BackgroundWork background;
    private final AccountEmailsGateway emails;

    public RequestNewPasswordUseCase(FindAccountByEmailGateway accounts, EmailLinks links, BackgroundWork background,
            AccountEmailsGateway emails) {
        if (accounts == null || links == null || background == null || emails == null) {
            throw new IllegalArgumentException("Request new password dependencies must not be null");
        }
        this.accounts = accounts;
        this.links = links;
        this.background = background;
        this.emails = emails;
    }

    /**
     * Sends the link, unless the email has no account, or got too many links in
     * the last hour. The caller learns neither.
     *
     * @throws InvalidEmailException when it can't be an email
     */
    public void execute(String email) {
        Email.validate(email).ifPresent(problem -> {
            throw new InvalidEmailException(problem);
        });
        Email typed = Email.of(email);
        background.doLater("new-password email", () -> sendLinkIfPossible(typed));
    }

    private void sendLinkIfPossible(Email typed) {
        Optional<Account> account = accounts.findAccountByEmail(typed);
        Optional<LinkToken> link = account.flatMap(owner -> links.create(owner, LinkPurpose.NEW_PASSWORD));
        link.ifPresent(secret -> emails.chooseNewPassword(typed, secret));
    }
}
