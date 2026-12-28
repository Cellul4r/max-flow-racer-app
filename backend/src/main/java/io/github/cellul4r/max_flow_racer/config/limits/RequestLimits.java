package io.github.cellul4r.max_flow_racer.config.limits;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.csrf.CsrfFilter;

/** How often one visitor may do something (SEC-4), or that everyone may, as in most automatic tests. */
public final class RequestLimits {
    private final TooManyRequestsFilter filter;

    private RequestLimits(TooManyRequestsFilter filter) {
        this.filter = filter;
    }

    static RequestLimits off() {
        return new RequestLimits(null);
    }

    static RequestLimits with(Limits limits, Counters counters) {
        return new RequestLimits(new TooManyRequestsFilter(limits, counters));
    }

    boolean isOn() {
        return filter != null;
    }

    /**
     * It stands behind the check for other websites, so none of them can use
     * up a visitor's tokens with a change, and in front of the trip to Google.
     */
    public void addTo(HttpSecurity http) {
        if (isOn()) {
            http.addFilterAfter(filter, CsrfFilter.class);
        }
    }
}
