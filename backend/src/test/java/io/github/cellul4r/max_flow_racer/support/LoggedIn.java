package io.github.cellul4r.max_flow_racer.support;

import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Sends a MockMvc request as someone who is logged in, without typing a password first. */
public final class LoggedIn {
    private LoggedIn() {
    }

    /**
     * With this account, as its login would be. Tests of one controller run
     * without Spring Security, so the request itself is told too who it is.
     */
    public static RequestPostProcessor loggedInAs(long accountId) {
        String name = Long.toString(accountId);
        return request -> {
            request.setUserPrincipal(() -> name);
            return SecurityMockMvcRequestPostProcessors.user(name).postProcessRequest(request);
        };
    }
}
