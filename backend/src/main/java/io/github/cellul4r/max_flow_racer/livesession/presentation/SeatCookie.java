package io.github.cellul4r.max_flow_racer.livesession.presentation;

import java.time.Duration;

import org.springframework.http.ResponseCookie;

import io.github.cellul4r.max_flow_racer.livesession.domain.player.SeatToken;
import io.github.cellul4r.max_flow_racer.shared.presentation.PlayerSeatCookie;

/**
 * The player's seat cookie: the only place that knows its name and flags.
 *
 * <ul>
 * <li>{@code HttpOnly}: page scripts can't read the token.</li>
 * <li>{@code Secure}: sent only over HTTPS. Browsers treat
 * {@code http://localhost} as secure, so local development still works; a
 * LAN address over plain HTTP does not.</li>
 * <li>{@code SameSite=Strict}: other sites can't make the browser act as the
 * player.</li>
 * <li>{@code Path=/api}: sent only to the API.</li>
 * <li>{@code Max-Age} of 12 hours from joining: a player who closes their
 * browser, or whose phone does, keeps their seat (LS-7e). The server decides
 * when the seat itself stops working ({@code SeatLifetime}).</li>
 * </ul>
 */
final class SeatCookie {
    static final String NAME = PlayerSeatCookie.NAME;
    static final String DESCRIPTION = PlayerSeatCookie.DESCRIPTION;

    private static final Duration MAX_AGE = Duration.ofHours(12);

    private SeatCookie() {
    }

    static ResponseCookie issue(SeatToken token) {
        return ResponseCookie.from(NAME, token.value())
                .path("/api")
                .maxAge(MAX_AGE)
                .secure(true)
                .httpOnly(true)
                .sameSite("Strict")
                .build();
    }
}
