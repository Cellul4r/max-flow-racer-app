package io.github.cellul4r.max_flow_racer.account.application.gateway;

/** Accounts for hosts who never registered, which only a development backend has. */
public interface DevelopmentAccountGateway {

    /**
     * Makes sure that an account with exactly this ID exists. One that is
     * already there stays as it is; a new one has no password, and people who
     * register later get other IDs.
     */
    void createIfMissing(long accountId);
}
