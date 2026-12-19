package io.github.cellul4r.max_flow_racer.livesession.presentation;

import org.springframework.http.ResponseCookie;

import io.github.cellul4r.max_flow_racer.livesession.domain.SeatToken;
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
 * <li>No {@code Max-Age}: it lasts until the browser closes. The reconnect
 * lifetime comes with LS-7.</li>
 * </ul>
 */
final class SeatCookie {
    static final String NAME = PlayerSeatCookie.NAME;
    static final String DESCRIPTION = PlayerSeatCookie.DESCRIPTION;

    private SeatCookie() {
    }

    static ResponseCookie issue(SeatToken token) {
        return ResponseCookie.from(NAME, token.value())
                .path("/api")
                .secure(true)
                .httpOnly(true)
                .sameSite("Strict")
                .build();
    }
}
