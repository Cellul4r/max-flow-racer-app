package io.github.cellul4r.max_flow_racer.account.presentation.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ChangePasswordRequestTest {

    /** With debug logging on, Spring writes the whole request object to the log. */
    @Test
    void neverShowsThePasswords() {
        assertEquals("ChangePasswordRequest[currentPassword=<hidden>, newPassword=<hidden>]",
                new ChangePasswordRequest("blue-river7", "green-lake8").toString());
    }
}
