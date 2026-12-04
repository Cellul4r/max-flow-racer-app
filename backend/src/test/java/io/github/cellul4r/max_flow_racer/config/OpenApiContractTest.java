package io.github.cellul4r.max_flow_racer.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;

import com.jayway.jsonpath.JsonPath;

import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** API docs are off by default, so this test turns them on like the dev and openapi profiles do. */
@SpringBootTest(properties = "springdoc.api-docs.enabled=true")
@ActiveProfiles("test")
@AutoConfigureMockMvc
class OpenApiContractTest extends PostgresContainerTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void documentsSuccessfulPreviewsAndCompactErrorsWithTheirActualSchemas() throws Exception {
        String operation = "$.paths['/api/problem-previews'].post.responses";
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(operation + "['200'].content['application/json'].schema['$ref']")
                        .value("#/components/schemas/GenerateProblemPreviewResponse"))
                .andExpect(jsonPath(operation + "['400'].content['application/json'].schema['$ref']")
                        .value("#/components/schemas/ApiErrorResponse"))
                .andExpect(jsonPath(operation + "['500'].content['application/json'].schema['$ref']")
                        .value("#/components/schemas/ApiErrorResponse"))
                .andExpect(jsonPath("$.components.schemas.ApiErrorResponse.properties.length()").value(2))
                .andExpect(jsonPath("$.components.schemas.ApiErrorResponse.required").value(hasItem("message")))
                .andExpect(jsonPath("$.components.schemas.FieldViolation.properties.length()").value(2))
                .andExpect(jsonPath("$.components.schemas.FieldViolation.required")
                        .value(hasItems("field", "message")));
    }

    @Test
    void documentsGameConfigurationReadsWithTheOwnerHeaderAndErrorSchemas() throws Exception {
        String list = "$.paths['/api/game-configurations'].get";
        String get = "$.paths['/api/game-configurations/{id}'].get";
        String response = "#/components/schemas/GameConfigurationResponse";
        String error = "#/components/schemas/ApiErrorResponse";
        String json = ".content['application/json'].schema";
        var result = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());

        result.andExpect(jsonPath(list + ".operationId").value("listGameConfigurations"))
                .andExpect(jsonPath(list + ".responses['200']" + json + ".type").value("array"))
                .andExpect(jsonPath(list + ".responses['200']" + json + ".items['$ref']").value(response))
                .andExpect(jsonPath(list + ".responses['400']" + json + "['$ref']").value(error))
                .andExpect(jsonPath(list + ".responses['500']" + json + "['$ref']").value(error));
        result.andExpect(jsonPath(get + ".operationId").value("getGameConfiguration"))
                .andExpect(jsonPath(get + ".responses['200']" + json + "['$ref']").value(response))
                .andExpect(jsonPath(get + ".responses['400']" + json + "['$ref']").value(error))
                .andExpect(jsonPath(get + ".responses['404']" + json + "['$ref']").value(error))
                .andExpect(jsonPath(get + ".responses['500']" + json + "['$ref']").value(error));
        for (String operation : new String[] {list, get}) {
            result.andExpect(jsonPath(operation + ".parameters[?(@.name == 'X-Owner-Id')].in")
                            .value(hasItem("header")))
                    .andExpect(jsonPath(operation + ".parameters[?(@.name == 'X-Owner-Id')].required")
                            .value(hasItem(true)));
        }
        result.andExpect(jsonPath("$.components.schemas.GameConfigurationResponse.required").value(hasItems(
                        "id", "revision", "title", "difficulty", "mode", "penaltiesEnabled", "spectatingEnabled",
                        "createdAt", "updatedAt", "rounds")))
                .andExpect(jsonPath("$.components.schemas.GameConfigurationResponse.required")
                        .value(not(hasItem("description"))))
                .andExpect(jsonPath("$.components.schemas.Round.required")
                        .value(hasItems("roundNumber", "timeLimitMinutes", "problemId")));
    }

    @Test
    void documentsGameConfigurationCreationWithADiscriminatedProblemSelection() throws Exception {
        String create = "$.paths['/api/game-configurations'].post";
        String json = ".content['application/json'].schema['$ref']";
        String schemas = "$.components.schemas";
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(create + ".operationId").value("createGameConfiguration"))
                .andExpect(jsonPath(create + ".requestBody.required").value(true))
                .andExpect(jsonPath(create + ".requestBody" + json)
                        .value("#/components/schemas/GameConfigurationRequest"))
                .andExpect(jsonPath(create + ".responses['201']" + json)
                        .value("#/components/schemas/GameConfigurationResponse"))
                .andExpect(jsonPath(create + ".responses['400']" + json)
                        .value("#/components/schemas/ApiErrorResponse"))
                .andExpect(jsonPath(create + ".responses['500']" + json)
                        .value("#/components/schemas/ApiErrorResponse"))
                .andExpect(jsonPath(create + ".parameters[?(@.name == 'X-Owner-Id')].required")
                        .value(hasItem(true)))
                .andExpect(jsonPath(schemas + ".GameConfigurationRequest.required").value(hasItems(
                        "title", "difficulty", "mode", "penaltiesEnabled", "spectatingEnabled", "rounds")))
                .andExpect(jsonPath(schemas + ".GameConfigurationRequest.required")
                        .value(not(hasItem("description"))))
                .andExpect(jsonPath(schemas + ".RoundRequest.required")
                        .value(hasItems("roundNumber", "timeLimitMinutes", "problem")))
                .andExpect(jsonPath(schemas + ".ProblemSelectionRequest.discriminator.propertyName").value("type"))
                .andExpect(jsonPath(schemas + ".ProblemSelectionRequest.discriminator.mapping.PREVIEW")
                        .value("#/components/schemas/PreviewProblemRequest"))
                .andExpect(jsonPath(schemas + ".ProblemSelectionRequest.discriminator.mapping.EXISTING")
                        .value("#/components/schemas/ExistingProblemRequest"))
                .andExpect(jsonPath(schemas + ".ProblemSelectionRequest.oneOf[*]['$ref']").value(hasItems(
                        "#/components/schemas/PreviewProblemRequest", "#/components/schemas/ExistingProblemRequest")))
                .andExpect(jsonPath(schemas + ".PreviewProblemRequest.required")
                        .value(hasItems("requestedSeed", "generatorVersion")))
                .andExpect(jsonPath(schemas + ".ExistingProblemRequest.required").value(hasItem("problemId")))
                // Swagger UI cannot build an example for this oneOf, so "Try it out" would start from {}.
                .andExpect(jsonPath(schemas + ".ProblemSelectionRequest.example.type").value("PREVIEW"))
                .andExpect(jsonPath(schemas + ".ProblemSelectionRequest.example.requestedSeed").value("42"))
                .andExpect(jsonPath(schemas + ".ProblemSelectionRequest.example.generatorVersion").value("dag-v1"));
    }

    @Test
    void documentsGameConfigurationUpdateWithExpectedRevisionAndConflict() throws Exception {
        String update = "$.paths['/api/game-configurations/{id}'].put";
        String json = ".content['application/json'].schema['$ref']";
        String error = "#/components/schemas/ApiErrorResponse";
        String schemas = "$.components.schemas";
        var result = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());

        result.andExpect(jsonPath(update + ".operationId").value("updateGameConfiguration"))
                .andExpect(jsonPath(update + ".requestBody.required").value(true))
                .andExpect(jsonPath(update + ".requestBody" + json)
                        .value("#/components/schemas/UpdateGameConfigurationRequest"))
                .andExpect(jsonPath(update + ".responses['200']" + json)
                        .value("#/components/schemas/GameConfigurationResponse"))
                .andExpect(jsonPath(update + ".parameters[?(@.name == 'X-Owner-Id')].in").value(hasItem("header")))
                .andExpect(jsonPath(update + ".parameters[?(@.name == 'X-Owner-Id')].required")
                        .value(hasItem(true)))
                .andExpect(jsonPath(schemas + ".UpdateGameConfigurationRequest.required")
                        .value(hasItems("expectedRevision", "configuration")))
                .andExpect(jsonPath(schemas + ".UpdateGameConfigurationRequest.properties.configuration['$ref']")
                        .value("#/components/schemas/GameConfigurationRequest"));
        for (String status : new String[] {"400", "404", "409", "500"}) {
            result.andExpect(jsonPath(update + ".responses['" + status + "']" + json).value(error));
        }
    }

    @Test
    void documentsGameConfigurationDeletionWithNoContent() throws Exception {
        String delete = "$.paths['/api/game-configurations/{id}'].delete";
        String json = ".content['application/json'].schema['$ref']";
        String error = "#/components/schemas/ApiErrorResponse";
        var result = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());

        result.andExpect(jsonPath(delete + ".operationId").value("deleteGameConfiguration"))
                .andExpect(jsonPath(delete + ".requestBody").doesNotExist())
                .andExpect(jsonPath(delete + ".responses['204']").exists())
                .andExpect(jsonPath(delete + ".responses['204'].content").doesNotExist())
                .andExpect(jsonPath(delete + ".responses['200']").doesNotExist())
                .andExpect(jsonPath(delete + ".parameters[?(@.name == 'X-Owner-Id')].in").value(hasItem("header")))
                .andExpect(jsonPath(delete + ".parameters[?(@.name == 'X-Owner-Id')].required")
                        .value(hasItem(true)));
        for (String status : new String[] {"400", "404", "500"}) {
            result.andExpect(jsonPath(delete + ".responses['" + status + "']" + json).value(error));
        }
    }

    @Test
    void documentsTheProblemReadWithTheOwnerHeaderAndErrorSchemas() throws Exception {
        String get = "$.paths['/api/problems/{id}'].get";
        String json = ".content['application/json'].schema['$ref']";
        String error = "#/components/schemas/ApiErrorResponse";
        String schemas = "$.components.schemas";
        var result = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());

        result.andExpect(jsonPath(get + ".operationId").value("getProblem"))
                .andExpect(jsonPath(get + ".responses['200']" + json).value("#/components/schemas/ProblemResponse"))
                .andExpect(jsonPath(get + ".parameters[?(@.name == 'X-Owner-Id')].in").value(hasItem("header")))
                .andExpect(jsonPath(get + ".parameters[?(@.name == 'X-Owner-Id')].required").value(hasItem(true)));
        for (String status : new String[] {"400", "404", "500"}) {
            result.andExpect(jsonPath(get + ".responses['" + status + "']" + json).value(error));
        }
        result.andExpect(jsonPath(schemas + ".ProblemResponse.required").value(hasItems(
                        "id", "difficulty", "requestedSeed", "generatorVersion", "createdAt", "graph")))
                .andExpect(jsonPath(schemas + ".ProblemResponse.properties.ownerId").doesNotExist())
                .andExpect(jsonPath(schemas + ".ProblemResponse.properties.referenceMaxFlow").doesNotExist())
                .andExpect(jsonPath(schemas + ".ProblemResponse.properties.graph['$ref']")
                        .value("#/components/schemas/Graph"))
                .andExpect(jsonPath(schemas + ".Graph.required").value(hasItems("nodes", "edges", "source", "sink")))
                .andExpect(jsonPath(schemas + ".Node.required").value(hasItems("id", "label")))
                .andExpect(jsonPath(schemas + ".Edge.required").value(hasItems("id", "from", "to", "capacity")));
    }

    @Test
    void documentsSessionLaunchAndReadWithTheOwnerHeaderAndATextJoinCode() throws Exception {
        String launch = "$.paths['/api/sessions'].post";
        String get = "$.paths['/api/sessions/{id}'].get";
        String json = ".content['application/json'].schema['$ref']";
        String response = "#/components/schemas/GameSessionResponse";
        String error = "#/components/schemas/ApiErrorResponse";
        String schemas = "$.components.schemas";
        var result = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());

        result.andExpect(jsonPath(launch + ".operationId").value("launchSession"))
                .andExpect(jsonPath(launch + ".requestBody.content['application/json'].schema['$ref']")
                        .value("#/components/schemas/LaunchSessionRequest"))
                .andExpect(jsonPath(launch + ".responses['201']" + json).value(response))
                .andExpect(jsonPath(get + ".operationId").value("getGameSession"))
                .andExpect(jsonPath(get + ".responses['200']" + json).value(response))
                .andExpect(jsonPath(get + ".responses['503']").doesNotExist());
        for (String status : new String[] {"400", "404", "503", "500"}) {
            result.andExpect(jsonPath(launch + ".responses['" + status + "']" + json).value(error));
        }
        for (String status : new String[] {"400", "404", "500"}) {
            result.andExpect(jsonPath(get + ".responses['" + status + "']" + json).value(error));
        }
        for (String operation : new String[] {launch, get}) {
            result.andExpect(jsonPath(operation + ".parameters[?(@.name == 'X-Owner-Id')].in")
                            .value(hasItem("header")))
                    .andExpect(jsonPath(operation + ".parameters[?(@.name == 'X-Owner-Id')].required")
                            .value(hasItem(true)));
        }
        result.andExpect(jsonPath(schemas + ".LaunchSessionRequest.required").value(hasItem("configurationId")))
                .andExpect(jsonPath(schemas + ".GameSessionResponse.properties.joinCode.type").value("string"))
                .andExpect(jsonPath(schemas + ".GameSessionResponse.properties.joinCode.pattern")
                        .value("^[0-9]{6}$"))
                .andExpect(jsonPath(schemas + ".GameSessionResponse.properties.hostId").doesNotExist())
                .andExpect(jsonPath(schemas + ".GameSessionResponse.required").value(hasItems(
                        "id", "joinCode", "state", "title", "difficulty", "mode", "penaltiesEnabled",
                        "spectatingEnabled", "launchedAt", "rounds")))
                .andExpect(jsonPath(schemas + ".GameSessionResponse.required")
                        .value(not(hasItem("sourceConfigurationId"))))
                .andExpect(jsonPath(schemas + ".GameSessionResponse.required").value(not(hasItem("description"))))
                .andExpect(jsonPath(schemas + ".SessionRoundResponse.required")
                        .value(hasItems("roundNumber", "problemId", "timeLimitMinutes", "state")))
                .andExpect(jsonPath(schemas + ".Round.required")
                        .value(hasItems("roundNumber", "timeLimitMinutes", "problemId")));
    }

    /**
     * The frontend client is generated one folder per tag, so every operation
     * needs exactly one tag naming its backend module. A controller without
     * {@code @Tag} would otherwise land in a controller-named folder.
     */
    @Test
    void groupsEveryOperationUnderItsModuleTag() throws Exception {
        String docs = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Set<String> modules = Set.of("problems", "game-configurations", "live-sessions");
        Map<String, Map<String, Map<String, Object>>> paths = JsonPath.read(docs, "$.paths");
        List<String> untagged = new ArrayList<>();

        paths.forEach((path, operations) -> operations.forEach((method, operation) -> {
            Object tags = operation.get("tags");
            if (!(tags instanceof List<?> list) || list.size() != 1 || !modules.contains(list.get(0))) {
                untagged.add(method.toUpperCase() + " " + path + " " + tags);
            }
        }));

        assertEquals(List.of(), untagged);
        mvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.paths['/api/sessions'].post.tags[0]").value("live-sessions"))
                .andExpect(jsonPath("$.paths['/api/game-configurations'].get.tags[0]").value("game-configurations"))
                .andExpect(jsonPath("$.paths['/api/problem-previews'].post.tags[0]").value("problems"))
                .andExpect(jsonPath("$.paths['/api/problems/{id}'].get.tags[0]").value("problems"));
    }
}
