package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import java.security.Principal;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;

import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import io.github.cellul4r.max_flow_racer.shared.presentation.PlayerSeatCookie;
import io.github.cellul4r.max_flow_racer.shared.presentation.Visitor;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * Keeps who the browser could be: the player of its seat cookie (LS-6a), and
 * the host whose login it carries (HOST-AUTH HA-4). Cookies arrive only on
 * the HTTP handshake, but the page says a moment later, on STOMP's CONNECT,
 * whose page it is, so both wait in the connection's attributes. So does the
 * internet address, for {@link LiveConnectionLimits}. The handshake itself is
 * never refused here: CONNECT decides.
 */
public final class LiveHandshakeInterceptor implements HandshakeInterceptor {
    /** Whose connections are counted together (SEC-4). */
    static final String ADDRESS = "liveAddress";
    static final String SEAT_TOKEN = "liveSeatToken";
    static final String HOST_LOGIN = "liveHostLogin";

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler handler,
            Map<String, Object> attributes) {
        if (request instanceof ServletServerHttpRequest servlet) {
            HttpServletRequest browser = servlet.getServletRequest();
            attributes.put(ADDRESS, Visitor.of(browser));
            seatCookie(browser).ifPresent(token -> attributes.put(SEAT_TOKEN, token));
            hostLogin(browser).ifPresent(login -> attributes.put(HOST_LOGIN, login));
        }
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler handler,
            Exception exception) {
        // Nothing to do once the connection is open.
    }

    private static Optional<String> seatCookie(HttpServletRequest browser) {
        if (browser.getCookies() == null) {
            return Optional.empty();
        }
        return Arrays.stream(browser.getCookies())
                .filter(cookie -> PlayerSeatCookie.NAME.equals(cookie.getName()))
                .map(Cookie::getValue)
                .findFirst();
    }

    /** Without a session it is the development host, whom CONNECT knows by itself. */
    private static Optional<HostLogin> hostLogin(HttpServletRequest browser) {
        Principal account = browser.getUserPrincipal();
        HttpSession login = browser.getSession(false);
        return account == null || login == null
                ? Optional.empty()
                : Optional.of(new HostLogin(Long.parseLong(account.getName()), login.getId()));
    }
}
