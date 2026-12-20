package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;

import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import io.github.cellul4r.max_flow_racer.shared.presentation.PlayerSeatCookie;

import jakarta.servlet.http.Cookie;

/**
 * Keeps the seat cookie the handshake carried (LS-6a). The cookie arrives only
 * on the HTTP handshake, but the player is identified a moment later on
 * STOMP's CONNECT, so it waits in the connection's attributes. The handshake
 * itself is never refused here: CONNECT decides.
 */
public final class LiveHandshakeInterceptor implements HandshakeInterceptor {
    static final String SEAT_TOKEN = "liveSeatToken";

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler handler,
            Map<String, Object> attributes) {
        seatCookie(request).ifPresent(token -> attributes.put(SEAT_TOKEN, token));
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler handler,
            Exception exception) {
        // Nothing to do once the connection is open.
    }

    private static Optional<String> seatCookie(ServerHttpRequest request) {
        if (!(request instanceof ServletServerHttpRequest servlet) || servlet.getServletRequest().getCookies() == null) {
            return Optional.empty();
        }
        return Arrays.stream(servlet.getServletRequest().getCookies())
                .filter(cookie -> PlayerSeatCookie.NAME.equals(cookie.getName()))
                .map(Cookie::getValue)
                .findFirst();
    }
}
