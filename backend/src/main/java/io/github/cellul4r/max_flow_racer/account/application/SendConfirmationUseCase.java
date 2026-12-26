package io.github.cellul4r.max_flow_racer.account.application;

import io.github.cellul4r.max_flow_racer.account.application.error.EmailAlreadyConfirmedException;
import io.github.cellul4r.max_flow_racer.account.application.error.NotLoggedInException;
import io.github.cellul4r.max_flow_racer.account.application.error.TooManyEmailsException;
import io.github.cellul4r.max_flow_racer.account.application.gateway.AccountEmailsGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.BackgroundWork;
import io.github.cellul4r.max_flow_racer.account.application.gateway.FindAccountGateway;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.LinkPurpose;
import io.github.cellul4r.max_flow_racer.account.domain.LinkToken;

/** Someone who is logged in asks for a new link to confirm their email (HOST-AUTH HA-6). */
public final class SendConfirmationUseCase {
    private final FindAccountGateway accounts;
    private final EmailLinks links;
    private final BackgroundWork background;
    private final AccountEmailsGateway emails;

    public SendConfirmationUseCase(FindAccountGateway accounts, EmailLinks links, BackgroundWork background,
            AccountEmailsGateway emails) {
        if (accounts == null || links == null || background == null || emails == null) {
            throw new IllegalArgumentException("Send confirmation dependencies must not be null");
        }
        this.accounts = accounts;
        this.links = links;
        this.background = background;
        this.emails = emails;
    }

    /**
     * Sends a new link, which replaces the older one.
     *
     * @throws NotLoggedInException when the account no longer exists
     * @throws EmailAlreadyConfirmedException when there is nothing to confirm
     * @throws TooManyEmailsException when they already got every link of this hour
     */
    public void execute(long accountId) {
        Account account = accounts.findById(accountId).orElseThrow(NotLoggedInException::new);
        if (account.emailConfirmed()) {
            throw new EmailAlreadyConfirmedException();
        }
        LinkToken link = links.create(account, LinkPurpose.CONFIRM_EMAIL).orElseThrow(TooManyEmailsException::new);
        background.doLater("confirmation email", () -> emails.confirmEmail(account.email(), link));
    }
}
