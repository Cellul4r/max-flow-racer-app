package io.github.cellul4r.max_flow_racer.livesession;

import static io.github.cellul4r.max_flow_racer.support.LoggedIn.loggedInAs;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;


import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;
import io.github.cellul4r.max_flow_racer.support.TestAccounts;

/**
 * The whole launch path for real: HTTP, use case, JPA adapter and Postgres.
 * Configurations are created through their own API, as a host would.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LiveSessionApiIntegrationTest extends PostgresContainerTest {

    private static final String SESSIONS = "/api/sessions";
    private static final String CONFIGURATIONS = "/api/game-configurations";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void launchedSessionWaitsInTheLobbyWithAFrozenCopyAndCanBeReadBack() throws Exception {
        long host = newHost();
        MvcResult configuration = createConfiguration(host, "Friday race");
        long configurationId = longAt(configuration, "$.id");

        MvcResult launched = launch(host, configurationId)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.state").value("LOBBY"))
                .andExpect(jsonPath("$.joinCode").value(matchesPattern("[0-9]{6}")))
                .andExpect(jsonPath("$.sourceConfigurationId").value(configurationId))
                .andExpect(jsonPath("$.title").value("Friday race"))
                .andExpect(jsonPath("$.mode").value("CHALLENGE"))
                .andExpect(jsonPath("$.penaltiesEnabled").value(true))
                .andExpect(jsonPath("$.rounds.length()").value(2))
                .andExpect(jsonPath("$.rounds[0].problemId").value(longAt(configuration, "$.rounds[0].problemId")))
                .andExpect(jsonPath("$.rounds[1].problemId").value(longAt(configuration, "$.rounds[1].problemId")))
                .andExpect(jsonPath("$.rounds[1].timeLimitMinutes").value(10))
                .andExpect(jsonPath("$.rounds[*].state").value(everyItem(is("PENDING"))))
                .andReturn();
        long sessionId = longAt(launched, "$.id");
        assertThat(launched.getResponse().getHeader("Location"), endsWith(SESSIONS + "/" + sessionId));

        mvc.perform(get(SESSIONS + "/" + sessionId).with(loggedInAs(host)))
                .andExpect(status().isOk())
                .andExpect(sameGameAs(launched.getResponse().getContentAsString()));
    }

    @Test
    void anotherHostCanNeitherLaunchTheConfigurationNorSeeTheSession() throws Exception {
        long host = newHost();
        long stranger = newHost();
        long configurationId = longAt(createConfiguration(host, "Mine"), "$.id");
        long sessionId = longAt(launch(host, configurationId).andExpect(status().isCreated()).andReturn(), "$.id");

        launch(stranger, configurationId)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("We couldn't find that game configuration."));
        mvc.perform(get(SESSIONS + "/" + sessionId).with(loggedInAs(stranger)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("We couldn't find that game session."));
        launch(host, Long.MAX_VALUE)
                .andExpect(status().isNotFound());
        mvc.perform(get(SESSIONS + "/" + Long.MAX_VALUE).with(loggedInAs(host)))
                .andExpect(status().isNotFound());
    }

    /** FR-018: the session keeps what was launched, whatever happens to the configuration later. */
    @Test
    void editingOrDeletingTheConfigurationLeavesTheSessionUnchanged() throws Exception {
        long host = newHost();
        MvcResult configuration = createConfiguration(host, "Before");
        long configurationId = longAt(configuration, "$.id");
        long keptProblem = longAt(configuration, "$.rounds[0].problemId");
        MvcResult launched = launch(host, configurationId).andExpect(status().isCreated()).andReturn();
        long sessionId = longAt(launched, "$.id");
        String asLaunched = launched.getResponse().getContentAsString();

        String edit = """
                { "expectedRevision": 0, "configuration": %s }
                """.formatted(configurationBody("After", existing(1, keptProblem)));
        mvc.perform(put(CONFIGURATIONS + "/" + configurationId).with(loggedInAs(host))
                        .contentType(MediaType.APPLICATION_JSON).content(edit))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rounds.length()").value(1));
        mvc.perform(get(SESSIONS + "/" + sessionId).with(loggedInAs(host)))
                .andExpect(status().isOk())
                .andExpect(sameGameAs(asLaunched));

        mvc.perform(delete(CONFIGURATIONS + "/" + configurationId).with(loggedInAs(host)))
                .andExpect(status().isNoContent());
        mvc.perform(get(SESSIONS + "/" + sessionId).with(loggedInAs(host)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sourceConfigurationId").value(nullValue()))
                .andExpect(jsonPath("$.title").value("Before"))
                .andExpect(jsonPath("$.rounds.length()").value(2));
    }

    @Test
    void launchingOneConfigurationTwiceGivesTwoSessionsWithTheirOwnCodes() throws Exception {
        long host = newHost();
        long configurationId = longAt(createConfiguration(host, "Twice"), "$.id");

        MvcResult first = launch(host, configurationId).andExpect(status().isCreated()).andReturn();
        MvcResult second = launch(host, configurationId).andExpect(status().isCreated()).andReturn();

        assertThat(longAt(second, "$.id"), not(longAt(first, "$.id")));
        assertThat(textAt(second, "$.joinCode"), not(textAt(first, "$.joinCode")));
        assertEquals(configurationId, longAt(second, "$.sourceConfigurationId"));
    }

    private long newHost() {
        return TestAccounts.newHost(jdbc);
    }

    private ResultActions launch(long host, long configurationId) throws Exception {
        return mvc.perform(post(SESSIONS).with(loggedInAs(host)).contentType(MediaType.APPLICATION_JSON)
                .content("{ \"configurationId\": %d }".formatted(configurationId)));
    }

    /** A two-round Challenge Mode configuration: 5 then 10 minutes. */
    private MvcResult createConfiguration(long host, String title) throws Exception {
        return mvc.perform(post(CONFIGURATIONS).with(loggedInAs(host)).contentType(MediaType.APPLICATION_JSON)
                        .content(configurationBody(title, preview(1, 5, "11"), preview(2, 10, "22"))))
                .andExpect(status().isCreated())
                .andReturn();
    }

    private static String configurationBody(String title, String... rounds) {
        return """
                { "title": "%s", "description": null, "difficulty": "EASY", "mode": "CHALLENGE",
                  "penaltiesEnabled": true, "spectatingEnabled": false, "rounds": [ %s ] }
                """.formatted(title, String.join(", ", rounds));
    }

    private static String preview(int roundNumber, int minutes, String seed) {
        return """
                { "roundNumber": %d, "timeLimitMinutes": %d,
                  "problem": { "type": "PREVIEW", "requestedSeed": "%s", "generatorVersion": "dag-v1" } }
                """.formatted(roundNumber, minutes, seed);
    }

    private static String existing(int roundNumber, long problemId) {
        return """
                { "roundNumber": %d, "timeLimitMinutes": 5, "problem": { "type": "EXISTING", "problemId": %d } }
                """.formatted(roundNumber, problemId);
    }

    /**
     * The same game as {@code expected}, every field equal except
     * {@code serverTime}, which is when each answer was made.
     */
    private static ResultMatcher sameGameAs(String expected) {
        return result -> {
            String actual = result.getResponse().getContentAsString();
            assertNotNull(JsonPath.read(actual, "$.serverTime"));
            assertEquals(withoutServerTime(expected), withoutServerTime(actual));
        };
    }

    private static Object withoutServerTime(String json) {
        return JsonPath.parse(json).delete("$.serverTime").json();
    }

    private static long longAt(MvcResult result, String path) throws Exception {
        Number value = JsonPath.read(result.getResponse().getContentAsString(), path);
        return value.longValue();
    }

    private static String textAt(MvcResult result, String path) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), path);
    }
}
