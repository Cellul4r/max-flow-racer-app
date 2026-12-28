package io.github.cellul4r.max_flow_racer.config;

import static io.github.cellul4r.max_flow_racer.support.LoggedIn.loggedInAs;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;

/** The guard in front of every controller: a URL that nobody listed as open asks for a login. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityIntegrationTest extends PostgresContainerTest {
    private static final MockHttpServletRequestBuilder UNKNOWN_PIN = get("/api/join-codes/000000");
    private static final MockHttpServletRequestBuilder MY_ACCOUNT = get("/api/accounts/me");

    private static final ResultMatcher PLEASE_LOG_IN =
            content().json("{\"message\": \"Please log in first.\"}", JsonCompareMode.STRICT);

    @Autowired
    private MockMvc mvc;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping urls;

    @Autowired
    private ApplicationContext context;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void aVisitorCanReadWithoutALogin() throws Exception {
        mvc.perform(UNKNOWN_PIN).andExpect(status().isNotFound()).andExpect(jsonPath("$.message").isNotEmpty());
    }

    /** Our own page needs no token first, which Spring Security would ask for by default. */
    @Test
    void aVisitorCanSendWithoutALogin() throws Exception {
        mvc.perform(wrongRegistration().header("Sec-Fetch-Site", "same-origin")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length()").value(2));
    }

    @Test
    void aLinkOnAnotherWebsiteStillOpens() throws Exception {
        mvc.perform(get("/api/game-configurations").with(loggedInAs(986_003)).header("Sec-Fetch-Site", "cross-site"))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
    }

    /**
     * Goes through every URL that the backend has. A new one is closed until
     * somebody opens it, and then this list asks whether that was on purpose.
     */
    @Test
    void onlyTheseUrlsAreOpen() throws Exception {
        Set<String> open = new TreeSet<>();
        for (Url url : everyUrl()) {
            if (!asksForALogin(url)) {
                open.add(url.toString());
            }
        }

        assertEquals(String.join("\n",
                "/api/accounts POST",
                "/api/confirm-email POST",
                "/api/forgot-password POST",
                "/api/join-codes/{joinCode} GET",
                "/api/login POST",
                "/api/login/methods GET",
                "/api/logout POST",
                "/api/new-password POST",
                "/api/problem-previews POST",
                "/api/seats POST",
                "/api/seats/me DELETE",
                "/api/seats/me GET",
                "/api/seats/me/avatar PUT",
                "/api/seats/me/results GET",
                "/api/seats/me/rounds/{roundNumber}/attempt GET",
                "/api/seats/me/rounds/{roundNumber}/attempt/final-answer POST",
                "/api/seats/me/rounds/{roundNumber}/attempt/move-to-step POST",
                "/api/seats/me/rounds/{roundNumber}/attempt/moves POST",
                "/api/seats/me/rounds/{roundNumber}/attempt/redo POST",
                "/api/seats/me/rounds/{roundNumber}/attempt/restart POST",
                "/api/seats/me/rounds/{roundNumber}/attempt/undo POST",
                "/api/seats/me/rounds/{roundNumber}/results GET"), String.join("\n", open));
    }

    /**
     * Goes through every URL that changes something, so a new one is covered
     * by itself. The login doesn't help: it is the host's own browser that the
     * other website uses (SEC-1).
     */
    @Test
    void anotherWebsiteCanChangeNothing() throws Exception {
        Set<String> refused = new TreeSet<>();
        Set<String> unprotected = new TreeSet<>();
        for (Url url : everyUrl()) {
            if (url.method() != RequestMethod.GET) {
                (refusesAnotherWebsite(url) ? refused : unprotected).add(url.toString());
            }
        }

        assertEquals("", String.join("\n", unprotected));
        assertTrue(refused.contains("/api/sessions/{id}/end POST"), refused.toString());
    }

    /**
     * A browser hides our answers from other websites, unless a header allows
     * them. Our pages and the API share one address, so nobody needs it (SEC-2).
     */
    @Test
    void noOtherWebsiteMayReadOurAnswers() throws Exception {
        Set<String> readable = new TreeSet<>();
        for (Url url : everyUrl()) {
            if (allowsAnotherWebsite(url.visit()) || allowsAnotherWebsite(url.askingFirst())) {
                readable.add(url.toString());
            }
        }

        assertEquals("", String.join("\n", readable));
    }

    @Test
    void aUrlThatDoesNotExistAsksForALoginToo() throws Exception {
        for (var madeUp : List.of(get("/api/made-up"), post("/api/made-up"), get("/made-up"), get("/error"))) {
            mvc.perform(madeUp).andExpect(status().isUnauthorized()).andExpect(PLEASE_LOG_IN);
        }
        mvc.perform(get("/api/made-up").with(loggedInAs(1))).andExpect(status().isNotFound());
    }

    /** The shortcut of a development backend is off unless a setting switches it on. */
    @Test
    void typingAHostsNumberIsNoLogin() throws Exception {
        mvc.perform(get("/api/game-configurations").header("X-Owner-Id", 1))
                .andExpect(status().isUnauthorized()).andExpect(PLEASE_LOG_IN);
    }

    @Test
    void aLoginOpensTheHostUrls() throws Exception {
        mvc.perform(get("/api/game-configurations").with(loggedInAs(986_001)))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
    }

    /** Whoever runs the server asks this without a login. */
    @Test
    void theHealthCheckIsOpen() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
    }

    /** Nobody finds a page here either after logging in: the site has login pages of its own. */
    @Test
    void springSecurityAddsNoPagesOfItsOwn() throws Exception {
        for (var page : List.of(get("/login"), get("/logout"), post("/logout"))) {
            mvc.perform(page.with(loggedInAs(1))).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").isNotEmpty());
        }
    }

    /** Without accounts of its own, Spring Boot makes one up and prints its password in the log. */
    @Test
    void thereIsNoMadeUpUser() {
        assertEquals(Map.of(), context.getBeansOfType(UserDetailsService.class));
    }

    @Test
    void onlySomeoneWhoIsLoggedInHasAnAccountToSee() throws Exception {
        mvc.perform(MY_ACCOUNT).andExpect(status().isUnauthorized()).andExpect(PLEASE_LOG_IN);
    }

    /**
     * Only a login is remembered, so players and visitors cost the database
     * nothing. By default Spring Security would save a session for everyone
     * it refuses, to remember which page they wanted.
     */
    @Test
    void visitingLeavesNoCookieAndNoSession() throws Exception {
        int before = savedSessions();

        mvc.perform(UNKNOWN_PIN).andExpect(header().doesNotExist("Set-Cookie"));
        mvc.perform(wrongRegistration()).andExpect(header().doesNotExist("Set-Cookie"));
        mvc.perform(MY_ACCOUNT).andExpect(header().doesNotExist("Set-Cookie"));

        assertEquals(before, savedSessions());
    }

    /** A request that is refused never even looks for its controller. */
    private boolean asksForALogin(Url url) throws Exception {
        MvcResult visit = mvc.perform(url.visit()).andReturn();
        boolean refused = visit.getResponse().getContentAsString().contains("Please log in first.");
        if (refused) {
            assertEquals(401, visit.getResponse().getStatus());
            assertNull(visit.getHandler(), url.toString());
        }
        return refused;
    }

    /** Refused before its controller is even looked for. */
    private boolean refusesAnotherWebsite(Url url) throws Exception {
        MvcResult attack = mvc.perform(url.visit().with(loggedInAs(986_002))
                .header("Sec-Fetch-Site", "cross-site")).andReturn();
        return attack.getResponse().getStatus() == 403 && attack.getHandler() == null;
    }

    /** Logged in, so the request gets past the guard to the controller, which could allow it too. */
    private boolean allowsAnotherWebsite(MockHttpServletRequestBuilder visit) throws Exception {
        return mvc.perform(visit.with(loggedInAs(986_004)).header("Origin", "https://evil.example"))
                .andReturn().getResponse().containsHeader("Access-Control-Allow-Origin");
    }

    private List<Url> everyUrl() {
        return urls.getHandlerMethods().keySet().stream()
                .flatMap(mapping -> mapping.getPatternValues().stream()
                        .flatMap(path -> methodsOf(mapping).stream().map(method -> new Url(method, path))))
                .toList();
    }

    private static Set<RequestMethod> methodsOf(RequestMappingInfo mapping) {
        Set<RequestMethod> methods = mapping.getMethodsCondition().getMethods();
        return methods.isEmpty() ? Set.of(RequestMethod.GET, RequestMethod.POST) : methods;
    }

    private static MockHttpServletRequestBuilder wrongRegistration() {
        return post("/api/accounts").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"ann\", \"password\": \"short\"}");
    }

    private int savedSessions() {
        return jdbc.queryForObject("SELECT count(*) FROM spring_session", Integer.class);
    }

    /** One URL of the backend, such as {@code /api/sessions/{id}/end POST}. */
    private record Url(RequestMethod method, String path) {
        MockHttpServletRequestBuilder visit() {
            return request(method.asHttpMethod(), address());
        }

        /** Before most changes a browser asks whether the other website may send them. */
        MockHttpServletRequestBuilder askingFirst() {
            return options(address()).header("Access-Control-Request-Method", method);
        }

        private String address() {
            return path.replaceAll("\\{\\w+}", "1");
        }

        @Override
        public String toString() {
            return path + " " + method;
        }
    }
}
