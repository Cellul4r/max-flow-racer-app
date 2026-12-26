package io.github.cellul4r.max_flow_racer.account.presentation;

import java.util.List;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;

import jakarta.servlet.Filter;

/** Logging in with Google (HOST-AUTH HA-5), or that it is off, because the server has no settings for it. */
public final class GoogleLogin {
    private final List<Filter> filters;

    private GoogleLogin(List<Filter> filters) {
        this.filters = filters;
    }

    public static GoogleLogin off() {
        return new GoogleLogin(List.of());
    }

    /** The first filter sends the browser to Google, and the second takes it in when it comes back. */
    public static GoogleLogin with(Filter toGoogle, Filter backFromGoogle) {
        return new GoogleLogin(List.of(toGoogle, backFromGoogle));
    }

    public boolean isOn() {
        return !filters.isEmpty();
    }

    /** They are in front of the question who is logged in, because nobody is yet. */
    public void addTo(HttpSecurity http) {
        filters.forEach(http::addFilter);
    }
}
