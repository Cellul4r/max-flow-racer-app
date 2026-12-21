package io.github.cellul4r.max_flow_racer.gameconfiguration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.greaterThan;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;

/**
 * Integration test of the game configuration API: the whole application
 * (controller, use cases, problem generator, JPA) runs against a throwaway
 * PostgreSQL container, and MockMvc sends requests into Spring MVC without a
 * real server. Each test uses fresh owner IDs, so tests never share rows and
 * need no clean-up. X-Owner-Id is a temporary stand-in for host
 * authentication (FR-006).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GameConfigurationApiIntegrationTest extends PostgresContainerTest {

    private static final String URL = "/api/game-configurations";
    private static final String OWNER_HEADER = "X-Owner-Id";
    private static final AtomicLong OWNERS = new AtomicLong(800_000);

    @Autowired
    private MockMvc mvc;

    @Test
    void createdConfigurationIsReadBackWithServerGeneratedProblems() throws Exception {
        long owner = newOwner();

        MvcResult created = mvc.perform(post(URL).header(OWNER_HEADER, owner)
                        .contentType(MediaType.APPLICATION_JSON).content(configuration("Week 3 quiz",
                                preview(1, "11"), preview(2, "22"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.revision").value(0))
                .andExpect(jsonPath("$.title").value("Week 3 quiz"))
                .andExpect(jsonPath("$.rounds.length()").value(2))
                .andExpect(jsonPath("$.rounds[0].problemId").value(greaterThan(0)))
                .andExpect(jsonPath("$.rounds[1].problemId").value(greaterThan(0)))
                .andReturn();
        long id = longAt(created, "$.id");
        assertNotEquals(longAt(created, "$.rounds[0].problemId"), longAt(created, "$.rounds[1].problemId"));
        assertThat(created.getResponse().getHeader("Location"), endsWith(URL + "/" + id));

        mvc.perform(get(URL + "/" + id).header(OWNER_HEADER, owner))
                .andExpect(status().isOk())
                .andExpect(content().json(created.getResponse().getContentAsString(), JsonCompareMode.STRICT));
        mvc.perform(get(URL).header(OWNER_HEADER, owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id));
    }

    @Test
    void updateWithTheCurrentRevisionSucceedsAndAStaleRetryIsRefusedWithoutChanges() throws Exception {
        long owner = newOwner();
        MvcResult created = create(owner, "Draft");
        long id = longAt(created, "$.id");
        long keptProblem = longAt(created, "$.rounds[0].problemId");
        long replacedProblem = longAt(created, "$.rounds[1].problemId");
        // Regenerate round 2 (FR-024): keep round 1 as EXISTING and send a new PREVIEW seed for round 2.
        String update = """
                { "expectedRevision": 0, "configuration": %s }
                """.formatted(configuration("Final", existing(1, keptProblem), preview(2, "99")));

        mvc.perform(put(URL + "/" + id).header(OWNER_HEADER, owner)
                        .contentType(MediaType.APPLICATION_JSON).content(update))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(1))
                .andExpect(jsonPath("$.title").value("Final"))
                .andExpect(jsonPath("$.rounds[0].problemId").value(keptProblem))
                .andExpect(jsonPath("$.rounds[1].problemId").value(greaterThan(0)))
                .andExpect(result -> assertNotEquals(replacedProblem, longAt(result, "$.rounds[1].problemId")));

        mvc.perform(put(URL + "/" + id).header(OWNER_HEADER, owner)
                        .contentType(MediaType.APPLICATION_JSON).content(update.replace("\"Final\"", "\"Stale\"")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Game configuration revision has changed"));

        mvc.perform(get(URL + "/" + id).header(OWNER_HEADER, owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(1))
                .andExpect(jsonPath("$.title").value("Final"));
    }

    @Test
    void anotherOwnerCanNeitherSeeChangeNorDeleteTheConfiguration() throws Exception {
        long owner = newOwner();
        long stranger = newOwner();
        MvcResult created = create(owner, "Private");
        long id = longAt(created, "$.id");
        String update = """
                { "expectedRevision": 0, "configuration": %s }
                """.formatted(configuration("Hijacked", preview(1, "5")));

        mvc.perform(get(URL + "/" + id).header(OWNER_HEADER, stranger))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Game configuration not found"));
        mvc.perform(put(URL + "/" + id).header(OWNER_HEADER, stranger)
                        .contentType(MediaType.APPLICATION_JSON).content(update))
                .andExpect(status().isNotFound());
        mvc.perform(delete(URL + "/" + id).header(OWNER_HEADER, stranger))
                .andExpect(status().isNotFound());
        mvc.perform(get(URL).header(OWNER_HEADER, stranger))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));

        mvc.perform(get(URL + "/" + id).header(OWNER_HEADER, owner))
                .andExpect(status().isOk())
                .andExpect(content().json(created.getResponse().getContentAsString(), JsonCompareMode.STRICT));
    }

    @Test
    void deletedConfigurationIsGone() throws Exception {
        long owner = newOwner();
        long id = longAt(create(owner, "Temporary"), "$.id");

        mvc.perform(delete(URL + "/" + id).header(OWNER_HEADER, owner))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        mvc.perform(get(URL + "/" + id).header(OWNER_HEADER, owner))
                .andExpect(status().isNotFound());
        mvc.perform(delete(URL + "/" + id).header(OWNER_HEADER, owner))
                .andExpect(status().isNotFound());
        mvc.perform(get(URL).header(OWNER_HEADER, owner))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    /** FR-017: incomplete or invalid setup remains unsaved. */
    @Test
    void rejectedCreationsSaveNothing() throws Exception {
        long owner = newOwner();

        // Each rule the host can break comes back under its field, in the editor's own words.
        expectFieldError(post(URL), owner, configuration("Old generator", preview(1, "1").replace("dag-v1", "dag-v0")),
                "rounds[0].problem", "This round needs a new problem. Regenerate it.");
        expectFieldError(post(URL), owner, configuration("Borrowed problem", existing(1, 1)),
                "rounds[0].problem", "This round needs a new problem. Regenerate it.");
        expectFieldError(post(URL), owner, configuration("   ", preview(1, "1")), "title", "Enter a title.");
        expectFieldError(post(URL), owner,
                configuration("No time", preview(1, "1"), preview(2, "2").replace("\"timeLimitMinutes\": 5", "\"timeLimitMinutes\": 0")),
                "rounds[1].timeLimitMinutes", "Enter a whole number of minutes from 1 to 120.");
        expectFieldError(post(URL), owner,
                configuration("Guided penalties", preview(1, "1")).replace("\"CHALLENGE\"", "\"GUIDED\""),
                "penaltiesEnabled", "Penalties are only available in Challenge Mode.");

        mvc.perform(get(URL).header(OWNER_HEADER, owner))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    /** An update's rule errors sit under configuration., where its body keeps the settings. */
    @Test
    void rejectedUpdatesNameTheFieldInsideTheConfigurationAndChangeNothing() throws Exception {
        long owner = newOwner();
        long id = longAt(create(owner, "Draft"), "$.id");
        String update = """
                { "expectedRevision": 0, "configuration": %s }
                """.formatted(configuration(" ", preview(1, "1")));

        expectFieldError(put(URL + "/" + id), owner, update, "configuration.title", "Enter a title.");

        mvc.perform(get(URL + "/" + id).header(OWNER_HEADER, owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(0))
                .andExpect(jsonPath("$.title").value("Draft"));
    }

    private void expectFieldError(MockHttpServletRequestBuilder request, long owner, String body, String field,
            String message) throws Exception {
        mvc.perform(request.header(OWNER_HEADER, owner).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(message))
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value(field))
                .andExpect(jsonPath("$.errors[0].message").value(message));
    }

    private static long newOwner() {
        return OWNERS.incrementAndGet();
    }

    private MvcResult create(long owner, String title) throws Exception {
        return mvc.perform(post(URL).header(OWNER_HEADER, owner).contentType(MediaType.APPLICATION_JSON)
                        .content(configuration(title, preview(1, "11"), preview(2, "22"))))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn();
    }

    /** A Challenge Mode configuration with the given rounds. */
    private static String configuration(String title, String... rounds) {
        return """
                { "title": "%s", "description": null, "difficulty": "EASY", "mode": "CHALLENGE",
                  "penaltiesEnabled": true, "spectatingEnabled": false, "rounds": [ %s ] }
                """.formatted(title, String.join(", ", rounds));
    }

    private static String preview(int roundNumber, String seed) {
        return """
                { "roundNumber": %d, "timeLimitMinutes": 5,
                  "problem": { "type": "PREVIEW", "requestedSeed": "%s", "generatorVersion": "dag-v1" } }
                """.formatted(roundNumber, seed);
    }

    private static String existing(int roundNumber, long problemId) {
        return """
                { "roundNumber": %d, "timeLimitMinutes": 5, "problem": { "type": "EXISTING", "problemId": %d } }
                """.formatted(roundNumber, problemId);
    }

    private static long longAt(MvcResult result, String path) throws Exception {
        Number value = JsonPath.read(result.getResponse().getContentAsString(), path);
        return value.longValue();
    }
}
