package io.github.cellul4r.max_flow_racer.account.application.support;

import java.util.ArrayList;
import java.util.List;

import io.github.cellul4r.max_flow_racer.account.application.gateway.AccountEmailsGateway;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.LinkToken;

/** Writes down every email in the place of an email service. */
public final class SentEmails implements AccountEmailsGateway {
    private final List<String> sent = new ArrayList<>();
    private final List<LinkToken> links = new ArrayList<>();

    @Override
    public void passwordChanged(Email to) {
        sent.add("password changed: " + to.value());
    }

    @Override
    public void chooseNewPassword(Email to, LinkToken link) {
        sent.add("choose a new password: " + to.value());
        links.add(link);
    }

    @Override
    public void confirmEmail(Email to, LinkToken link) {
        sent.add("confirm: " + to.value());
        links.add(link);
    }

    @Override
    public void googleLoginAdded(Email to) {
        sent.add("Google login added: " + to.value());
    }

    @Override
    public void passwordRemoved(Email to) {
        sent.add("password removed: " + to.value());
    }

    /** The secret in the newest email with a link. */
    public String lastLink() {
        return links.getLast().value();
    }

    /** Each email as its kind and receiver, in order. */
    public List<String> sent() {
        return List.copyOf(sent);
    }
}
