package io.github.cellul4r.max_flow_racer.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import io.github.cellul4r.max_flow_racer.support.Browser;
import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;

/** Hosting with nothing but a real login (HOST-AUTH HA-3): two people who registered, each with their own games. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class HostLoginIntegrationTest extends PostgresContainerTest {
    private static final String GAMES = "/api/game-configurations";
    private static final String PASSWORD = "blue-river7";
    private static int people;

    @Autowired
    private MockMvc mvc;

    private Browser ann;
    private Browser ben;

    @BeforeEach
    void twoHostsLogIn() throws Exception {
        ann = loggedIn("ann.host" + ++people + "@school.com");
        ben = loggedIn("ben.host" + people + "@school.com");
    }

    @Test
    void aHostSavesAndLaunchesAGameThatNobodyElseSees() throws Exception {
        int saved = idOf(201, ann.send(newGame()));
        int launched = idOf(201, ann.send(launch(saved)));

        assertEquals(List.of(saved), JsonPath.read(ann.send(get(GAMES)).getContentAsString(), "$[*].id"));
        assertEquals(200, ann.send(get("/api/sessions/" + launched)).getStatus());

        assertEquals("[]", ben.send(get(GAMES)).getContentAsString());
        for (MockHttpServletRequestBuilder annsGame : List.of(get(GAMES + "/" + saved), delete(GAMES + "/" + saved),
                launch(saved), get("/api/sessions/" + launched), post("/api/sessions/" + launched + "/end"))) {
            assertEquals(404, ben.send(annsGame).getStatus());
        }
    }

    @Test
    void afterLoggingOutTheGamesAreClosed() throws Exception {
        int saved = idOf(201, ann.send(newGame()));

        ann.send(post("/api/logout"));

        assertEquals(401, ann.send(get(GAMES + "/" + saved)).getStatus());
    }

    private Browser loggedIn(String email) throws Exception {
        var browser = new Browser(mvc);
        assertEquals(201, browser.register(email, PASSWORD));
        assertEquals(200, browser.logIn(email, PASSWORD));
        return browser;
    }

    private static MockHttpServletRequestBuilder newGame() {
        return post(GAMES).contentType(MediaType.APPLICATION_JSON).content("""
                { "title": "Friday race", "difficulty": "EASY", "mode": "GUIDED", "penaltiesEnabled": false,
                  "spectatingEnabled": false, "rounds": [ { "roundNumber": 1, "timeLimitMinutes": 5, "problem":
                    { "type": "PREVIEW", "requestedSeed": "31", "generatorVersion": "dag-v1" } } ] }
                """);
    }

    private static MockHttpServletRequestBuilder launch(int savedGame) {
        return post("/api/sessions").contentType(MediaType.APPLICATION_JSON)
                .content("{ \"configurationId\": %d }".formatted(savedGame));
    }

    private static int idOf(int status, MockHttpServletResponse answer) throws Exception {
        assertEquals(status, answer.getStatus());
        return JsonPath.read(answer.getContentAsString(), "$.id");
    }
}
