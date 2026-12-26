package io.github.cellul4r.max_flow_racer.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import jakarta.servlet.http.Cookie;

/** A browser as MockMvc doesn't have one: it keeps its login cookie and sends it with each request. */
public final class Browser {
    private static final String LOGIN_COOKIE = "__Host-mfr_login";

    private final MockMvc mvc;
    private Cookie cookie;

    public Browser(MockMvc mvc) {
        this.mvc = mvc;
    }

    public int register(String email, String password) throws Exception {
        return send(json(post("/api/accounts"), "email", email, "password", password)).getStatus();
    }

    public int logIn(String email, String password) throws Exception {
        return send(json(post("/api/login"), "email", email, "password", password)).getStatus();
    }

    public int changePassword(String current, String next) throws Exception {
        return send(json(post("/api/accounts/me/password"), "currentPassword", current, "newPassword", next))
                .getStatus();
    }

    /** 200 when someone is, and 401 when nobody is. */
    public int whoIsLoggedIn() throws Exception {
        return send(get("/api/accounts/me")).getStatus();
    }

    public MockHttpServletResponse send(MockHttpServletRequestBuilder request) throws Exception {
        MockHttpServletResponse answer = mvc.perform(cookie == null ? request : request.cookie(cookie))
                .andReturn().getResponse();
        Cookie given = answer.getCookie(LOGIN_COOKIE);
        if (given != null) {
            cookie = given;
        }
        return answer;
    }

    /** What the cookie holds, so a test can compare it or give it to someone else. */
    public String cookieValue() {
        return cookie.getValue();
    }

    /** The login cookie as the browser sends it, for requests that don't go through MockMvc. */
    public String loginCookie() {
        return LOGIN_COOKIE + "=" + cookie.getValue();
    }

    /** Someone who got hold of this browser's cookie. */
    public Browser thief() {
        var thief = new Browser(mvc);
        thief.cookie = cookie;
        return thief;
    }

    public static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String... namesAndValues) {
        var body = new StringBuilder("{");
        for (int i = 0; i < namesAndValues.length; i += 2) {
            body.append(i == 0 ? "" : ", ")
                    .append("\"%s\": \"%s\"".formatted(namesAndValues[i], namesAndValues[i + 1]));
        }
        return request.contentType(MediaType.APPLICATION_JSON).content(body.append("}").toString());
    }
}
