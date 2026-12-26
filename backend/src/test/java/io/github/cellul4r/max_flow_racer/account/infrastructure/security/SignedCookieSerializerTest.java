package io.github.cellul4r.max_flow_racer.account.infrastructure.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.session.web.http.CookieSerializer.CookieValue;
import org.springframework.session.web.http.DefaultCookieSerializer;

import jakarta.servlet.http.Cookie;

/** Spring Session gives and gets the login's plain ID; the browser only ever has it with the signature. */
class SignedCookieSerializerTest {
    private final CookieSignature signature = new CookieSignature("a-secret-with-32-characters-0001");
    private final DefaultCookieSerializer cookies = new DefaultCookieSerializer();
    private final SignedCookieSerializer signed = new SignedCookieSerializer(cookies, signature);

    @BeforeEach
    void writePlainText() {
        cookies.setCookieName("login");
        cookies.setUseBase64Encoding(false);
    }

    @Test
    void theBrowserGetsTheIdWithItsSignature() {
        assertEquals(signature.sign("login-1"), written("login-1").getValue());
    }

    @Test
    void theIdIsReadBackFromTheSignedCookie() {
        assertEquals(List.of("login-1"), signed.readCookieValues(requestWith(signature.sign("login-1"))));
    }

    @Test
    void aCookieWithoutTheSignatureCountsAsNoCookie() {
        assertEquals(List.of(), signed.readCookieValues(requestWith("login-1")));
        assertEquals(List.of(), signed.readCookieValues(new MockHttpServletRequest()));
    }

    /** Spring Session asks for an empty value at the logout. Only an empty cookie is deleted by the browser at once. */
    @Test
    void loggingOutStillDeletesTheCookie() {
        Cookie deleted = written("");

        assertEquals("", deleted.getValue());
        assertEquals(0, deleted.getMaxAge());
    }

    @Test
    void needsTheCookiesAndTheSignature() {
        assertThrows(IllegalArgumentException.class, () -> new SignedCookieSerializer(null, signature));
        assertThrows(IllegalArgumentException.class, () -> new SignedCookieSerializer(cookies, null));
    }

    private Cookie written(String value) {
        var response = new MockHttpServletResponse();
        signed.writeCookieValue(new CookieValue(new MockHttpServletRequest(), response, value));
        return response.getCookie("login");
    }

    private static MockHttpServletRequest requestWith(String value) {
        var request = new MockHttpServletRequest();
        request.setCookies(new Cookie("login", value));
        return request;
    }
}
