package io.github.cellul4r.max_flow_racer.account.application.gateway;

import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.LinkToken;

/**
 * Sends the emails about an account. The email service can be slow, so call it
 * through {@link BackgroundWork}, after everything is saved. It never fails:
 * an email that could not be sent is only written to the log.
 */
public interface AccountEmailsGateway {
    /** So the owner notices when somebody else did it. */
    void passwordChanged(Email to);

    /** With the link to the page where the person chooses a new password. */
    void chooseNewPassword(Email to, LinkToken link);

    /** With the link to the page where the person says that this is their email. */
    void confirmEmail(Email to, LinkToken link);

    /** Google can open the account from now on, beside its password. So the owner notices when somebody else did it. */
    void googleLoginAdded(Email to);

    /** Google can open the account from now on, and its password is gone, because its email was never confirmed. */
    void passwordRemoved(Email to);
}
