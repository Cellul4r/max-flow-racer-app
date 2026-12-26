package io.github.cellul4r.max_flow_racer.account.presentation;

import java.io.IOException;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

import io.github.cellul4r.max_flow_racer.account.application.error.NotLoggedInException;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

/**
 * What Spring Security answers when a URL needs a login and there is none:
 * 401 with the usual error body. No controller has run by then, so
 * {@link AccountExceptionHandler} can't answer it.
 */
public final class NotLoggedInEntryPoint implements AuthenticationEntryPoint {
    private final JsonMapper json;

    public NotLoggedInEntryPoint(JsonMapper json) {
        if (json == null) {
            throw new IllegalArgumentException("JSON mapper must not be null");
        }
        this.json = json;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException refused)
            throws IOException {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        json.writeValue(response.getOutputStream(), new ApiErrorResponse(new NotLoggedInException().getMessage()));
    }
}
