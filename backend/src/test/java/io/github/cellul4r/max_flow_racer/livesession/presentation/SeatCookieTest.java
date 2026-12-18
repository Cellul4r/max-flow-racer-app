package io.github.cellul4r.max_flow_racer.livesession.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;

import io.github.cellul4r.max_flow_racer.livesession.domain.SeatToken;

class SeatCookieTest {
    private static final SeatToken TOKEN = new SeatToken("A".repeat(43));

    /**
     * HttpOnly keeps page scripts from reading it, Secure keeps it off plain
     * HTTP, SameSite=Strict keeps other sites from using it, and Path=/api
     * sends it only to the API. No Max-Age: it lasts until the browser closes.
     */
    @Test
    void issuesTheTokenAsAnApiOnlyHttpOnlySecureStrictBrowserSessionCookie() {
        ResponseCookie cookie = SeatCookie.issue(TOKEN);

        assertEquals("mfr_seat=" + "A".repeat(43) + "; Path=/api; Secure; HttpOnly; SameSite=Strict",
                cookie.toString());
    }

    @Test
    void theNameIsTheOneTheControllersRead() {
        assertEquals("mfr_seat", SeatCookie.NAME);
        assertEquals(SeatCookie.NAME, SeatCookie.issue(TOKEN).getName());
    }
}
