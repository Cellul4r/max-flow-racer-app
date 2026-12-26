package io.github.cellul4r.max_flow_racer.account.application.gateway;

/**
 * Everything the account module saves and reads, combined so one adapter
 * implements it all while each use case depends only on the role it uses
 * (interface segregation).
 */
public interface AccountRepository
        extends CreateAccountGateway, FindAccountGateway, FindAccountDetailsGateway, FindAccountByEmailGateway,
        FindPasswordLoginGateway, ChangePasswordGateway {
}
