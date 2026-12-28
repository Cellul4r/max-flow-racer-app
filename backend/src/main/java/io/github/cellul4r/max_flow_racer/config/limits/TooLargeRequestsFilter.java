package io.github.cellul4r.max_flow_racer.config.limits;

import java.io.IOException;

import org.springframework.http.HttpHeaders;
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
 * Refuses a request that is too large, by the size that it says itself and
 * before anybody reads it (SEC-4). Otherwise a few huge ones, for which nobody
 * needs a login, would fill the memory and end every game on this server.
 *
 * <p>The largest request of our pages, a move on a Hard network, needs about
 * 4 KB. When a URL needs more than {@link #MOST_BYTES} one day, such as for a
 * picture, give that URL a larger number and leave this one for all others.
 *
 * <p>A request that comes in pieces doesn't say its size, so it is refused as
 * well. Browsers always say it for what our pages send. (In HTTP/2 a request
 * could stay silent about it, but this server speaks only HTTP/1.1.)
 */
final class TooLargeRequestsFilter extends OncePerRequestFilter {
    static final int MOST_BYTES = 64 * 1024;

    private final JsonMapper json;

    TooLargeRequestsFilter(JsonMapper json) {
        this.json = json;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain next)
            throws ServletException, IOException {
        if (request.getContentLengthLong() > MOST_BYTES) {
            refuse(response, HttpStatus.CONTENT_TOO_LARGE, "This request is too large.");
        } else if (request.getHeader(HttpHeaders.TRANSFER_ENCODING) != null) {
            refuse(response, HttpStatus.LENGTH_REQUIRED, "This request doesn't say how large it is.");
        } else {
            next.doFilter(request, response);
        }
    }

    private void refuse(HttpServletResponse response, HttpStatus status, String sentence) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        json.writeValue(response.getOutputStream(), new ApiErrorResponse(sentence));
    }
}
