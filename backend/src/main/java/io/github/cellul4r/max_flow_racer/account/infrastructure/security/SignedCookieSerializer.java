package io.github.cellul4r.max_flow_racer.account.infrastructure.security;

import java.util.List;
import java.util.Optional;

import org.springframework.session.web.http.CookieSerializer;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Puts a signature on the login cookie. Another serializer still reads and
 * writes the cookie itself, with its name and flags; this one only signs the
 * login's ID on its way to the browser and checks it on its way back. A
 * cookie that this server did not sign counts as no cookie.
 */
public final class SignedCookieSerializer implements CookieSerializer {
    private final CookieSerializer cookies;
    private final CookieSignature signature;

    public SignedCookieSerializer(CookieSerializer cookies, CookieSignature signature) {
        if (cookies == null || signature == null) {
            throw new IllegalArgumentException("A signed cookie needs a cookie serializer and a signature");
        }
        this.cookies = cookies;
        this.signature = signature;
    }

    /** An empty value deletes the cookie, so it stays empty. */
    @Override
    public void writeCookieValue(CookieValue cookie) {
        String value = cookie.getCookieValue();
        cookies.writeCookieValue(new CookieValue(cookie.getRequest(), cookie.getResponse(),
                value.isEmpty() ? value : signature.sign(value)));
    }

    /** The IDs of the cookies with a right signature. */
    @Override
    public List<String> readCookieValues(HttpServletRequest request) {
        return cookies.readCookieValues(request).stream().map(signature::read).flatMap(Optional::stream).toList();
    }
}
