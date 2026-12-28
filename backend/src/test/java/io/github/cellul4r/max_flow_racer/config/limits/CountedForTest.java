package io.github.cellul4r.max_flow_racer.config.limits;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import io.github.cellul4r.max_flow_racer.livesession.domain.player.SeatToken;
import jakarta.servlet.http.Cookie;

/** What the server keeps in its memory of someone who is counted (SEC-4). */
class CountedForTest {
    private static final SeatToken SEAT = new SeatToken("a-real-seat-token-has-43-characters-in-it--");

    /** Whoever could read the memory must not be able to take a seat with it. */
    @Test
    void neverKeepsTheSecretOfASeat() {
        var request = new MockHttpServletRequest();
        request.setCookies(new Cookie("mfr_seat", SEAT.value()));

        assertEquals(Optional.of(SEAT.digest().value()), CountedFor.PLAYER.in(request));
    }
}
