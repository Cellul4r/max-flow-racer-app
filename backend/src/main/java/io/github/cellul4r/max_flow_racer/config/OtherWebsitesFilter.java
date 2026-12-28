package io.github.cellul4r.max_flow_racer.config;

import java.io.IOException;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiErrorResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

/**
 * Refuses every change that another website sends (CSRF, SEC-1). A browser
 * adds our cookies by itself, so without this a page elsewhere could end a
 * host's game in their name.
 *
 * <p>The browser says in {@code Sec-Fetch-Site} where a request comes from,
 * and no website can change that. Browsers from before 2023 only send
 * {@code Origin}, the address of the page, which must then be ours. Without
 * both it is no browser, and has nobody else's cookies to misuse.
 *
 * <p>Reading is always allowed, because links to us come from other websites.
 * So a GET must never change anything.
 */
final class OtherWebsitesFilter extends OncePerRequestFilter {
    private static final Set<String> ONLY_READ = Set.of("GET", "HEAD", "OPTIONS");
    private static final String OUR_PAGE = "same-origin";
    /** The person did it themselves, without any website. */
    private static final String NO_WEBSITE = "none";

    private final JsonMapper json;

    OtherWebsitesFilter(JsonMapper json) {
        this.json = json;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain next)
            throws ServletException, IOException {
        if (ONLY_READ.contains(request.getMethod()) || comesFromUs(request)) {
            next.doFilter(request, response);
        } else {
            refuse(response);
        }
    }

    private static boolean comesFromUs(HttpServletRequest request) {
        String website = request.getHeader("Sec-Fetch-Site");
        if (website != null) {
            return OUR_PAGE.equals(website) || NO_WEBSITE.equals(website);
        }
        String page = request.getHeader("Origin");
        return page == null || page.replaceFirst("^https?://", "").equalsIgnoreCase(request.getHeader("Host"));
    }

    private void refuse(HttpServletResponse response) throws IOException {
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        json.writeValue(response.getOutputStream(),
                new ApiErrorResponse("This request came from another website, so nothing was changed."));
    }
}
