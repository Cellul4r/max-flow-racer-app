package io.github.cellul4r.max_flow_racer.account.application.gateway;

/** Does work that nobody should wait for, such as sending an email. */
public interface BackgroundWork {
    /**
     * Returns at once; the work is done soon after. When it fails, or when too
     * much is waiting already, only the log says so. The name stands in the
     * log, so it must not contain anything private.
     */
    void doLater(String name, Runnable work);
}
