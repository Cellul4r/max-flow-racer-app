package io.github.cellul4r.max_flow_racer.account.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.InsufficientAuthenticationException;

import tools.jackson.databind.json.JsonMapper;

class NotLoggedInEntryPointTest {

    /** Only our own sentence, never why Spring Security refused. */
    @Test
    void answers401WithTheUsualErrorBody() throws Exception {
        var response = new MockHttpServletResponse();

        new NotLoggedInEntryPoint(new JsonMapper()).commence(new MockHttpServletRequest(), response,
                new InsufficientAuthenticationException("Full authentication is required"));

        assertEquals(401, response.getStatus());
        assertEquals("application/json", response.getContentType());
        assertEquals("{\"message\":\"Please log in first.\"}", response.getContentAsString());
    }

    @Test
    void needsAJsonMapper() {
        assertThrows(IllegalArgumentException.class, () -> new NotLoggedInEntryPoint(null));
    }
}
