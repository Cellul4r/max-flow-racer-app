package io.github.cellul4r.max_flow_racer.account.presentation.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ConfirmEmailRequestTest {

    /** With debug logging on, Spring writes the whole request object to the log. */
    @Test
    void neverShowsItsSecrets() {
        assertEquals("ConfirmEmailRequest[token=<hidden>]",
                new ConfirmEmailRequest("AAEC").toString());
    }
}
