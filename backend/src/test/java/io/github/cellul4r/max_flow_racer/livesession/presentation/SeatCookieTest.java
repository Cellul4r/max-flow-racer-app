package io.github.cellul4r.max_flow_racer.livesession.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;

import io.github.cellul4r.max_flow_racer.livesession.domain.player.SeatToken;

class SeatCookieTest {
    private static final SeatToken TOKEN = new SeatToken("A".repeat(43));

    /**
     * HttpOnly keeps page scripts from reading it, Secure keeps it off plain
     * HTTP, SameSite=Strict keeps other sites from using it, and Path=/api
     * sends it only to the API.
     */
    @Test
    void issuesTheTokenAsAnApiOnlyHttpOnlySecureStrictCookie() {
        ResponseCookie cookie = SeatCookie.issue(TOKEN);

        assertEquals("A".repeat(43), cookie.getValue());
        assertEquals("/api", cookie.getPath());
        assertTrue(cookie.isSecure());
        assertTrue(cookie.isHttpOnly());
        assertEquals("Strict", cookie.getSameSite());
    }

    /** LS-7e: a player who closes their browser, or whose phone does, keeps their seat for 12 hours (FR-103). */
    @Test
    void lastsTwelveHoursSoClosingTheBrowserKeepsTheSeat() {
        assertEquals(Duration.ofHours(12), SeatCookie.issue(TOKEN).getMaxAge());
    }

    /** A browser deletes a cookie only when the name, path, and flags are the ones it was set with (FR-113). */
    @Test
    void clearingItAsksTheBrowserToDeleteTheVerySameCookie() {
        ResponseCookie issued = SeatCookie.issue(TOKEN);
        ResponseCookie cleared = SeatCookie.clear();

        assertEquals("", cleared.getValue());
        assertEquals(Duration.ZERO, cleared.getMaxAge());
        assertEquals(issued.getName(), cleared.getName());
        assertEquals(issued.getPath(), cleared.getPath());
        assertEquals(issued.isSecure(), cleared.isSecure());
        assertEquals(issued.isHttpOnly(), cleared.isHttpOnly());
        assertEquals(issued.getSameSite(), cleared.getSameSite());
    }

    @Test
    void theNameIsTheOneTheControllersRead() {
        assertEquals("mfr_seat", SeatCookie.NAME);
        assertEquals(SeatCookie.NAME, SeatCookie.issue(TOKEN).getName());
    }
}
