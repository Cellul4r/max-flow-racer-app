package io.github.cellul4r.max_flow_racer.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import io.github.cellul4r.max_flow_racer.support.Browser;
import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;

/** The shortcut of a development backend, switched on: the frontend is host 1 without a login page. */
@SpringBootTest(properties = "max-flow-racer.development-host.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DevelopmentHostIntegrationTest extends PostgresContainerTest {
    private static final String GAMES = "/api/game-configurations";
    private static final String HEADER = "X-Owner-Id";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    /** Also in a database where nobody has registered yet: the game's owner must be an account. */
    @Test
    void theHeaderAloneMakesYouThatHost() throws Exception {
        saveGame(985_001, "The class of 985001");

        assertEquals(List.of("The class of 985001"), titles(new Browser(mvc).send(get(GAMES).header(HEADER, 985_001))));
        assertEquals(List.of(), titles(new Browser(mvc).send(get(GAMES).header(HEADER, 985_002))));
    }

    /** So the login pages can be built while the frontend still sends the header with every request. */
    @Test
    void aRealLoginComesFirst() throws Exception {
        saveGame(985_003, "Someone else's game");
        var browser = new Browser(mvc);
        browser.register("first@school.com", "blue-river7");
        browser.logIn("first@school.com", "blue-river7");

        assertEquals(List.of(), titles(browser.send(get(GAMES).header(HEADER, 985_003))));
    }

    @Test
    void itIsNotRememberedAsALogin() throws Exception {
        int before = savedSessions();

        MockHttpServletResponse answer = new Browser(mvc).send(get(GAMES).header(HEADER, 985_004));

        assertEquals(200, answer.getStatus());
        assertNull(answer.getHeader("Set-Cookie"));
        assertEquals(before, savedSessions());
    }

    /** It has no password and no end, and the login pages need the answer that nobody is logged in. */
    @Test
    void itIsNoRealLogin() throws Exception {
        for (MockHttpServletRequestBuilder own : List.of(get("/api/accounts/me"), post("/api/login/extend"),
                Browser.json(post("/api/accounts/me/password"), "currentPassword", "a", "newPassword", "b"),
                post("/api/accounts/me/confirmation-email"),
                Browser.json(put("/api/accounts/me/email"), "email", "a@school.com", "currentPassword", "b"))) {
            assertEquals(401, new Browser(mvc).send(own.header(HEADER, 1)).getStatus());
        }
    }

    private void saveGame(long host, String title) throws Exception {
        mvc.perform(post(GAMES).header(HEADER, host).contentType(MediaType.APPLICATION_JSON).content("""
                { "title": "%s", "difficulty": "EASY", "mode": "GUIDED", "penaltiesEnabled": false,
                  "spectatingEnabled": false, "rounds": [ { "roundNumber": 1, "timeLimitMinutes": 5, "problem":
                    { "type": "PREVIEW", "requestedSeed": "31", "generatorVersion": "dag-v1" } } ] }
                """.formatted(title))).andExpect(status().isCreated());
    }

    private static List<String> titles(MockHttpServletResponse answer) throws Exception {
        assertEquals(200, answer.getStatus());
        return JsonPath.read(answer.getContentAsString(), "$[*].title");
    }

    private int savedSessions() {
        return jdbc.queryForObject("SELECT count(*) FROM spring_session", Integer.class);
    }
}
