package io.github.cellul4r.max_flow_racer.account.framework.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.session.web.http.DefaultCookieSerializer;

import io.github.cellul4r.max_flow_racer.account.infrastructure.security.CookieSignature;
import io.github.cellul4r.max_flow_racer.account.infrastructure.security.SignedCookieSerializer;

/**
 * The login cookie: the only place that knows its name and flags.
 *
 * <ul>
 * <li>{@code __Host-} in the name: browsers refuse one that was set by
 * another subdomain or without the flags below. It needs {@code Path=/}.</li>
 * <li>{@code HttpOnly}: page scripts can't read it.</li>
 * <li>{@code Secure}: sent only over HTTPS; browsers treat
 * {@code http://localhost} as secure, so local development works.</li>
 * <li>{@code SameSite=Lax}: other sites can't send a POST with it. Not
 * Strict, because the browser comes back from Google's site (HA-5).</li>
 * <li>No end date: how long a login lasts is up to the server.</li>
 * <li>Signed: a login's ID copied from the database can't be used.</li>
 * </ul>
 */
@Configuration
public class LoginCookieConfiguration {
    private static final String NAME = "__Host-mfr_login";

    @Bean
    public CookieSerializer loginCookie(@Value("${max-flow-racer.login-cookie.secret}") String secret) {
        var cookie = new DefaultCookieSerializer();
        cookie.setCookieName(NAME);
        cookie.setCookiePath("/");
        cookie.setUseHttpOnlyCookie(true);
        cookie.setUseSecureCookie(true);
        cookie.setSameSite("Lax");
        cookie.setUseBase64Encoding(false);
        return new SignedCookieSerializer(cookie, new CookieSignature(secret));
    }
}
