package io.github.cellul4r.max_flow_racer.account.presentation.dto;

import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

class RegisterAccountRequestTest {

    /** With debug logging on, Spring writes the whole request object to the log. */
    @Test
    void neverShowsThePassword() {
        var request = new RegisterAccountRequest("ann@school.com", "blue-river7");

        assertFalse(request.toString().contains("blue-river7"));
    }
}
