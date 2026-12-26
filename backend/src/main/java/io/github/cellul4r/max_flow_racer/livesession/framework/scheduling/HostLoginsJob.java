package io.github.cellul4r.max_flow_racer.livesession.framework.scheduling;

import org.springframework.scheduling.annotation.Scheduled;

import io.github.cellul4r.max_flow_racer.livesession.application.host.CheckHostLoginsUseCase;

/**
 * Checks the logins of all open host pages every 10 seconds (HOST-AUTH HA-4),
 * so a live connection is open for at most that long after its login ended.
 * It only calls {@link CheckHostLoginsUseCase}, which tests call directly.
 * {@code max-flow-racer.host-logins.check-interval} sets the delay. It must
 * stay far below 30 minutes, or a host who explains for a long time is
 * logged out between two looks.
 */
public class HostLoginsJob {
    private final CheckHostLoginsUseCase checkHostLogins;

    public HostLoginsJob(CheckHostLoginsUseCase checkHostLogins) {
        if (checkHostLogins == null) {
            throw new IllegalArgumentException("The check of host logins must not be null");
        }
        this.checkHostLogins = checkHostLogins;
    }

    @Scheduled(fixedDelayString = "${max-flow-racer.host-logins.check-interval:10s}",
            initialDelayString = "${max-flow-racer.host-logins.check-interval:10s}")
    public void tick() {
        checkHostLogins.execute();
    }
}
