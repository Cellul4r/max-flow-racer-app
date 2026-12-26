package io.github.cellul4r.max_flow_racer.account.application.gateway;

/**
 * Everything the links in emails can do, combined so one adapter implements it
 * all while each use case depends only on the role it uses (interface
 * segregation).
 */
public interface EmailLinkRepository
        extends CreateEmailLinkGateway, ConfirmEmailGateway, ChooseNewPasswordGateway, CorrectEmailGateway {
}
