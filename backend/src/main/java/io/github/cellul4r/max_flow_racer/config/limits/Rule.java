package io.github.cellul4r.max_flow_racer.config.limits;

import java.util.List;
import java.util.function.IntPredicate;

import org.springframework.http.HttpMethod;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import io.github.cellul4r.max_flow_racer.shared.limits.Limit;
import jakarta.servlet.http.HttpServletRequest;

/**
 * One row of {@link Limits}: how often one address, player or host may do
 * {@code action} with these URLs together, and what they hear when it was too
 * often. Only answers with a status that {@code counts} use up the limit.
 */
record Rule(String action, CountedFor countedFor, List<Url> urls, Limit limit, IntPredicate counts,
        TooOften tooOften) {

    boolean isAbout(HttpServletRequest request) {
        return urls.stream().anyMatch(url -> url.requests().matches(request));
    }

    /** {@code requests} finds them the same way as Spring finds the controller, so no other spelling gets past. */
    record Url(HttpMethod method, String path, RequestMatcher requests) {
        static Url of(HttpMethod method, String path) {
            return new Url(method, path, PathPatternRequestMatcher.withDefaults().matcher(method, path));
        }

        /** Whoever may GET it may also ask for its headers alone (HEAD), which tells them as much. */
        static Url read(String path) {
            return new Url(HttpMethod.GET, path, PathPatternRequestMatcher.withDefaults().matcher(path));
        }
    }
}
