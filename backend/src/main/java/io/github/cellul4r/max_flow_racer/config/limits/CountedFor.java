package io.github.cellul4r.max_flow_racer.config.limits;

import java.util.Optional;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.util.UrlPathHelper;
import org.springframework.web.util.WebUtils;

import io.github.cellul4r.max_flow_racer.livesession.domain.player.SeatToken;
import io.github.cellul4r.max_flow_racer.shared.presentation.PlayerSeatCookie;
import io.github.cellul4r.max_flow_racer.shared.presentation.Visitor;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

/** Whose requests a {@link Rule} counts together (SEC-4). */
enum CountedFor {
    /** For what needs no seat and no login. A whole school is one of them. */
    ADDRESS {
        @Override
        Optional<String> in(HttpServletRequest request) {
            return Optional.of(Visitor.of(request));
        }
    },

    /** One player, whoever else sits behind the same address. */
    PLAYER {
        @Override
        Optional<String> in(HttpServletRequest request) {
            return Optional.ofNullable(WebUtils.getCookie(request, PlayerSeatCookie.NAME))
                    .flatMap(cookie -> seatIn(cookie, request));
        }
    },

    /** One account, from the login that Spring Security has found, on whichever device. */
    HOST {
        @Override
        Optional<String> in(HttpServletRequest request) {
            return Optional.ofNullable(SecurityContextHolder.getContext().getAuthentication())
                    .map(Authentication::getName);
        }
    };

    /** Who sent it. Empty without a seat or a login, and then the server refuses the request anyway. */
    abstract Optional<String> in(HttpServletRequest request);

    /**
     * Only the digest, so the secret isn't kept, and a very long cookie takes
     * no memory. It is read as {@code @CookieValue} reads it for the
     * controllers: decoded. Otherwise a player could write their seat in many
     * ways and have a bucket for each.
     */
    private static Optional<String> seatIn(Cookie cookie, HttpServletRequest request) {
        try {
            String token = UrlPathHelper.defaultInstance.decodeRequestString(request, cookie.getValue());
            return Optional.of(new SeatToken(token).digest().value());
        } catch (IllegalArgumentException cannotBeASeat) {
            return Optional.empty();
        }
    }
}
