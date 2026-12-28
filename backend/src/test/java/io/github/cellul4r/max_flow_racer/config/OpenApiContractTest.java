package io.github.cellul4r.max_flow_racer.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;

import com.jayway.jsonpath.JsonPath;

import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.hamcrest.Matchers.contains;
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
                .andExpect(jsonPath(list + ".responses['500']" + json + "['$ref']").value(error));
        result.andExpect(jsonPath(get + ".operationId").value("getGameConfiguration"))
                .andExpect(jsonPath(get + ".responses['200']" + json + "['$ref']").value(response))
                .andExpect(jsonPath(get + ".responses['400']" + json + "['$ref']").value(error))
                .andExpect(jsonPath(get + ".responses['404']" + json + "['$ref']").value(error))
                .andExpect(jsonPath(get + ".responses['500']" + json + "['$ref']").value(error));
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
                .andExpect(jsonPath(delete + ".responses['200']").doesNotExist());
        for (String status : new String[] {"400", "404", "500"}) {
            result.andExpect(jsonPath(delete + ".responses['" + status + "']" + json).value(error));
        }
    }

    @Test
    void documentsTheProblemReadAndItsErrorSchemas() throws Exception {
        String get = "$.paths['/api/problems/{id}'].get";
        String json = ".content['application/json'].schema['$ref']";
        String error = "#/components/schemas/ApiErrorResponse";
        String schemas = "$.components.schemas";
        var result = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());

        result.andExpect(jsonPath(get + ".operationId").value("getProblem"))
                .andExpect(jsonPath(get + ".responses['200']" + json).value("#/components/schemas/ProblemResponse"));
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
    void documentsSessionLaunchAndReadWithATextJoinCode() throws Exception {
        String launch = "$.paths['/api/sessions'].post";
        String get = "$.paths['/api/sessions/{id}'].get";
        String end = "$.paths['/api/sessions/{id}/end'].post";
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
                .andExpect(jsonPath(get + ".responses['503']").doesNotExist())
                .andExpect(jsonPath(end + ".operationId").value("endGame"))
                .andExpect(jsonPath(end + ".responses['200']" + json).value(response))
                .andExpect(jsonPath(end + ".responses['409']").doesNotExist());
        for (String status : new String[] {"400", "404", "503", "500"}) {
            result.andExpect(jsonPath(launch + ".responses['" + status + "']" + json).value(error));
        }
        for (String status : new String[] {"400", "404", "500"}) {
            result.andExpect(jsonPath(get + ".responses['" + status + "']" + json).value(error))
                    .andExpect(jsonPath(end + ".responses['" + status + "']" + json).value(error));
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

    /** LS-7f: both views say since when the host is away, when the game closes, and why it ended; null until then. */
    @Test
    void bothGameViewsDocumentTheHostsAbsenceAndTheEndReasonAsOptional() throws Exception {
        var result = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());

        for (String view : new String[] {"GameSessionResponse", "PlayerLobbyResponse"}) {
            String schema = "$.components.schemas." + view;
            result.andExpect(jsonPath(schema + ".properties.hostAwaySince.format").value("date-time"))
                    .andExpect(jsonPath(schema + ".properties.closesAt.format").value("date-time"))
                    .andExpect(jsonPath(schema + ".properties.endReason.enum")
                            .value(contains("COMPLETED", "HOST_LEFT", "ENDED_BY_HOST", "OPEN_TOO_LONG")))
                    .andExpect(jsonPath(schema + ".required").value(not(hasItem("hostAwaySince"))))
                    .andExpect(jsonPath(schema + ".required").value(not(hasItem("closesAt"))))
                    .andExpect(jsonPath(schema + ".required").value(not(hasItem("endReason"))));
        }
        result.andExpect(jsonPath("$.components.schemas.GameSessionResponse.properties.openUntil.format")
                        .value("date-time"))
                .andExpect(jsonPath("$.components.schemas.GameSessionResponse.required")
                        .value(not(hasItem("openUntil"))))
                .andExpect(jsonPath("$.components.schemas.PlayerLobbyResponse.properties.openUntil").doesNotExist());
    }

    /**
     * The lobby contract the frontend is generated from. The seat cookie is
     * sent by the browser itself, so no operation documents it as a
     * parameter, and no schema carries the seat token or the host.
     */
    @Test
    void documentsJoiningAndTheLobbyWithoutExposingTheSeatCookie() throws Exception {
        String docs = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String check = "$.paths['/api/join-codes/{joinCode}'].get";
        String join = "$.paths['/api/seats'].post";
        String me = "$.paths['/api/seats/me'].get";
        String avatar = "$.paths['/api/seats/me/avatar'].put";
        String leave = "$.paths['/api/seats/me'].delete";
        String list = "$.paths['/api/sessions/{sessionId}/players'].get";
        String remove = "$.paths['/api/sessions/{sessionId}/players/{playerId}'].delete";
        String json = ".content['application/json'].schema['$ref']";
        String schemas = "#/components/schemas/";

        Map<String, String> operationIds = Map.of(check, "checkJoinCode", join, "joinSession", me, "getMyLobby",
                avatar, "changeMyAvatar", leave, "leaveLobby", list, "listLobbyPlayers", remove, "removeLobbyPlayer");
        operationIds.forEach((operation, id) -> {
            assertEquals(id, JsonPath.read(docs, operation + ".operationId"));
            assertEquals(List.of("live-sessions"), JsonPath.read(docs, operation + ".tags"));
        });

        assertEquals(schemas + "SeatResponse", JsonPath.read(docs, join + ".responses['201']" + json));
        assertEquals(schemas + "SeatResponse", JsonPath.read(docs, join + ".responses['200']" + json));
        assertEquals(schemas + "PlayerLobbyResponse", JsonPath.read(docs, me + ".responses['200']" + json));
        assertEquals(schemas + "SeatResponse", JsonPath.read(docs, avatar + ".responses['200']" + json));
        assertEquals(Set.of("204", "409", "500"),
                JsonPath.<Map<String, Object>>read(docs, leave + ".responses").keySet());
        assertEquals(schemas + "HostLobbyPlayerResponse", JsonPath.read(docs,
                list + ".responses['200'].content['application/json'].schema.items['$ref']"));
        // LS-6e: only the host's rows say who is connected; players' rows never do.
        assertEquals(Set.of("playerId", "nickname", "avatar", "connected"),
                Set.copyOf(JsonPath.<List<String>>read(docs, "$.components.schemas.HostLobbyPlayerResponse.required")));
        assertEquals(List.of(), JsonPath.read(docs, "$.components.schemas.LobbyPlayerResponse.properties[?(@.connected)]"));
        assertEquals(schemas + "JoinSessionRequest",
                JsonPath.read(docs, join + ".requestBody.content['application/json'].schema['$ref']"));
        assertEquals(schemas + "ChangeAvatarRequest",
                JsonPath.read(docs, avatar + ".requestBody.content['application/json'].schema['$ref']"));
        Map<String, List<String>> errors = Map.of(
                check, List.of("400", "404", "409", "500"), join, List.of("400", "404", "409", "500"),
                me, List.of("401", "500"), avatar, List.of("400", "401", "409", "500"),
                leave, List.of("409", "500"), list, List.of("400", "404", "500"), remove, List.of("400", "404", "409", "500"));
        errors.forEach((operation, statuses) -> statuses.forEach(code -> assertEquals(
                schemas + "ApiErrorResponse", JsonPath.read(docs, operation + ".responses['" + code + "']" + json),
                operation + " " + code)));

        assertEquals(List.of(), JsonPath.read(docs, "$.paths..parameters[?(@.in == 'cookie')]"));
        assertEquals(List.of("^[0-9]{6}$"),
                JsonPath.read(docs, check + ".parameters[?(@.name == 'joinCode')].schema.pattern"));

        String components = "$.components.schemas.";
        assertEquals("string", JsonPath.read(docs, components + "JoinSessionRequest.properties.joinCode.type"));
        assertEquals("^[0-9]{6}$", JsonPath.read(docs, components + "JoinSessionRequest.properties.joinCode.pattern"));
        assertEquals(Set.of("joinCode", "nickname"),
                Set.copyOf(JsonPath.<List<String>>read(docs, components + "JoinSessionRequest.required")));
        assertEquals(List.of("avatar"), JsonPath.read(docs, components + "ChangeAvatarRequest.required"));
        assertEquals(List.of("CIRCLE", "SQUARE", "TRIANGLE", "DIAMOND", "PENTAGON", "HEXAGON", "STAR", "CROSS"),
                JsonPath.read(docs, components + "SeatResponse.properties.avatar.enum"));
        for (String response : new String[] {"SeatResponse", "LobbyPlayerResponse", "PlayerLobbyResponse"}) {
            Map<String, Object> properties = JsonPath.read(docs, components + response + ".properties");
            for (String hidden : new String[] {"seatToken", "seatTokenDigest", "hostId", "hostUserId", "joinCode"}) {
                assertEquals(false, properties.containsKey(hidden), response + " must not expose " + hidden);
            }
        }
        assertEquals(Set.of("playerId", "sessionId", "nickname", "avatar"),
                Set.copyOf(JsonPath.<List<String>>read(docs, components + "SeatResponse.required")));
    }

    @Test
    void documentsRegisteringAnAccount() throws Exception {
        String register = "$.paths['/api/accounts'].post";
        String json = ".content['application/json'].schema['$ref']";
        String schemas = "$.components.schemas";
        var result = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());

        result.andExpect(jsonPath(register + ".operationId").value("registerAccount"))
                .andExpect(jsonPath(register + ".parameters").doesNotExist())
                .andExpect(jsonPath(register + ".requestBody.required").value(true))
                .andExpect(jsonPath(register + ".requestBody" + json)
                        .value("#/components/schemas/RegisterAccountRequest"))
                .andExpect(jsonPath(register + ".responses['201']" + json)
                        .value("#/components/schemas/AccountResponse"))
                .andExpect(jsonPath(register + ".responses['200']").doesNotExist());
        for (String status : new String[] {"400", "409", "500", "503"}) {
            result.andExpect(jsonPath(register + ".responses['" + status + "']" + json)
                    .value("#/components/schemas/ApiErrorResponse"));
        }
        result.andExpect(jsonPath(schemas + ".RegisterAccountRequest.required").value(hasItems("email", "password")))
                .andExpect(jsonPath(schemas + ".AccountResponse.required").value(hasItem("email")))
                .andExpect(jsonPath(schemas + ".AccountResponse.properties.length()").value(1));
    }

    @Test
    void documentsChangingThePassword() throws Exception {
        String docs = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String change = "$.paths['/api/accounts/me/password'].post";
        String json = ".content['application/json'].schema['$ref']";
        String schemas = "#/components/schemas/";
        String request = "$.components.schemas.ChangePasswordRequest";

        assertEquals("changePassword", JsonPath.read(docs, change + ".operationId"));
        assertEquals(List.of("accounts"), JsonPath.read(docs, change + ".tags"));
        assertEquals(false, JsonPath.<Map<String, Object>>read(docs, change).containsKey("parameters"));
        assertEquals(Set.of("200", "400", "401", "500", "503"),
                JsonPath.<Map<String, Object>>read(docs, change + ".responses").keySet());
        assertEquals(schemas + "LoginResponse", JsonPath.read(docs, change + ".responses['200']" + json));
        for (String status : new String[] {"400", "401", "500", "503"}) {
            assertEquals(schemas + "ApiErrorResponse",
                    JsonPath.read(docs, change + ".responses['" + status + "']" + json));
        }
        assertEquals(schemas + "ChangePasswordRequest", JsonPath.read(docs, change + ".requestBody" + json));
        assertEquals(Set.of("currentPassword", "newPassword"),
                Set.copyOf(JsonPath.<List<String>>read(docs, request + ".required")));
        assertEquals(8, JsonPath.<Integer>read(docs, request + ".properties.newPassword.minLength"));
        assertEquals(128, JsonPath.<Integer>read(docs, request + ".properties.newPassword.maxLength"));
    }

    @Test
    void documentsTheLinksInEmails() throws Exception {
        String docs = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertEmailOperation(docs, "['/api/forgot-password'].post", "requestNewPassword", "ForgotPasswordRequest",
                Set.of("204", "400", "429", "500"));
        assertEmailOperation(docs, "['/api/new-password'].post", "chooseNewPassword", "NewPasswordRequest",
                Set.of("204", "400", "410", "500", "503"));
        assertEmailOperation(docs, "['/api/confirm-email'].post", "confirmEmail", "ConfirmEmailRequest",
                Set.of("204", "400", "410", "500"));
        assertEmailOperation(docs, "['/api/accounts/me/confirmation-email'].post", "sendConfirmationEmail", null,
                Set.of("204", "401", "409", "429", "500"));
        assertEmailOperation(docs, "['/api/accounts/me/email'].put", "correctEmail", "CorrectEmailRequest",
                Set.of("200", "400", "401", "409", "429", "500", "503"));

        String schemas = "$.components.schemas.";
        assertEquals(List.of("email"), JsonPath.read(docs, schemas + "ForgotPasswordRequest.required"));
        assertEquals(List.of("token"), JsonPath.read(docs, schemas + "ConfirmEmailRequest.required"));
        assertEquals(Set.of("token", "newPassword"),
                Set.copyOf(JsonPath.<List<String>>read(docs, schemas + "NewPasswordRequest.required")));
        assertEquals(8, JsonPath.<Integer>read(docs, schemas + "NewPasswordRequest.properties.newPassword.minLength"));
        assertEquals(Set.of("email", "currentPassword"),
                Set.copyOf(JsonPath.<List<String>>read(docs, schemas + "CorrectEmailRequest.required")));
        assertEquals("#/components/schemas/AccountResponse", JsonPath.read(docs, "$.paths['/api/accounts/me/email']"
                + ".put.responses['200'].content['application/json'].schema['$ref']"));
    }

    /** The URLs come from the same table as the limits (SEC-4), so none can be forgotten here. */
    @ParameterizedTest
    @CsvSource({"/api/join-codes/{joinCode}, get", "/api/seats, post", "/api/accounts, post",
            "/api/forgot-password, post", "/api/problem-previews, post", "/api/seats/me/avatar, put",
            "/api/seats/me/rounds/{roundNumber}/attempt/moves, post",
            "/api/seats/me/rounds/{roundNumber}/attempt/undo, post",
            "/api/seats/me/rounds/{roundNumber}/attempt/redo, post",
            "/api/seats/me/rounds/{roundNumber}/attempt/move-to-step, post",
            "/api/seats/me/rounds/{roundNumber}/attempt/restart, post",
            "/api/seats/me/rounds/{roundNumber}/attempt/final-answer, post", "/api/sessions, post",
            "/api/game-configurations, post", "/api/game-configurations/{id}, put"})
    void documentsThatSomeoneWhoAsksTooOftenHasToWait(String path, String method) throws Exception {
        String refused = "$.paths['" + path + "']." + method + ".responses['429']";

        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath(refused + ".content['application/json'].schema['$ref']")
                        .value("#/components/schemas/ApiErrorResponse"))
                .andExpect(jsonPath(refused + ".headers['Retry-After'].schema.type").value("integer"));
    }

    /** Every refusal has a sentence, and an answer without a body documents none. */
    private static void assertEmailOperation(String docs, String path, String id, String request, Set<String> codes) {
        String operation = "$.paths" + path;
        String json = ".content['application/json'].schema['$ref']";
        assertEquals(id, JsonPath.read(docs, operation + ".operationId"));
        assertEquals(List.of("accounts"), JsonPath.read(docs, operation + ".tags"));
        assertEquals(false, JsonPath.<Map<String, Object>>read(docs, operation).containsKey("parameters"), id);
        assertEquals(codes, JsonPath.<Map<String, Object>>read(docs, operation + ".responses").keySet(), id);
        if (request != null) {
            assertEquals("#/components/schemas/" + request, JsonPath.read(docs, operation + ".requestBody" + json));
        }
        for (String code : codes) {
            String answer = operation + ".responses['" + code + "']";
            if (code.equals("204")) {
                assertEquals(false, JsonPath.<Map<String, Object>>read(docs, answer).containsKey("content"), id);
            } else if (!code.equals("200")) {
                assertEquals("#/components/schemas/ApiErrorResponse", JsonPath.read(docs, answer + json), id + code);
            }
        }
    }

    /** The host comes from the login, so no operation asks who it is, and each one says what happens without a login. */
    @Test
    void documentsEveryHostOperationAsOneThatNeedsALogin() throws Exception {
        String docs = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Map<String, Map<String, Object>> paths = JsonPath.read(docs, "$.paths");
        int hostOperations = 0;
        for (var path : paths.entrySet()) {
            if (!path.getKey().matches("/api/(game-configurations|problems|sessions)(/.*)?")) {
                continue;
            }
            for (String method : path.getValue().keySet()) {
                String unauthorized = "$.paths['%s'].%s.responses['401']".formatted(path.getKey(), method);
                assertEquals("#/components/schemas/ApiErrorResponse",
                        JsonPath.read(docs, unauthorized + ".content['application/json'].schema['$ref']"), unauthorized);
                hostOperations++;
            }
        }
        assertEquals(17, hostOperations);
        assertEquals(List.of(), JsonPath.read(docs, "$.paths..parameters[?(@.in == 'header')]"));
        assertEquals(List.of(), JsonPath.read(docs, "$.paths..parameters[?(@.name =~ /(owner|host|account)Id/)]"));
    }

    /** The browser sends the login cookie by itself, so no operation documents it as a parameter. */
    @Test
    void documentsTheLoginWithoutExposingItsCookie() throws Exception {
        String docs = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String logIn = "$.paths['/api/login'].post";
        String logOut = "$.paths['/api/logout'].post";
        String extend = "$.paths['/api/login/extend'].post";
        String me = "$.paths['/api/accounts/me'].get";
        String json = ".content['application/json'].schema['$ref']";
        String schemas = "#/components/schemas/";

        Map.of(logIn, "logIn", extend, "extendLogin", logOut, "logOut", me, "getMyAccount").forEach((operation, id) -> {
            assertEquals(id, JsonPath.read(docs, operation + ".operationId"));
            assertEquals(List.of("accounts"), JsonPath.read(docs, operation + ".tags"));
            assertEquals(false, JsonPath.<Map<String, Object>>read(docs, operation).containsKey("parameters"), id);
        });
        Map<String, Set<String>> answers = Map.of(logIn, Set.of("200", "400", "401", "500", "503"),
                extend, Set.of("200", "401", "500"), logOut, Set.of("204", "500"), me, Set.of("200", "401", "500"));
        answers.forEach((operation, codes) -> {
            assertEquals(codes, JsonPath.<Map<String, Object>>read(docs, operation + ".responses").keySet());
            codes.stream().filter(code -> !code.startsWith("2")).forEach(code -> assertEquals(
                    schemas + "ApiErrorResponse",
                    JsonPath.read(docs, operation + ".responses['" + code + "']" + json), operation + " " + code));
        });
        assertEquals(schemas + "LogInRequest", JsonPath.read(docs, logIn + ".requestBody" + json));
        for (String operation : new String[] {logIn, extend, me}) {
            assertEquals(schemas + "LoginResponse", JsonPath.read(docs, operation + ".responses['200']" + json));
        }
        assertEquals(false, JsonPath.<Map<String, Object>>read(docs, logOut + ".responses['204']")
                .containsKey("content"));
        assertEquals(Set.of("email", "password"), Set.copyOf(
                JsonPath.<List<String>>read(docs, "$.components.schemas.LogInRequest.required")));
        assertEquals(Set.of("email", "emailConfirmed", "hasPassword", "loginEndsAt", "canExtend", "serverTime"),
                Set.copyOf(JsonPath.<List<String>>read(docs, "$.components.schemas.LoginResponse.required")));
    }

    /** Going to Google is a link and not a request of a page, so only the question whether it is on is listed. */
    @Test
    void theLoginPageCanAskWhichWaysToLogInThereAre() throws Exception {
        String docs = mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();
        String methods = "$.paths['/api/login/methods'].get";
        String json = ".content['application/json'].schema['$ref']";
        String schemas = "#/components/schemas/";

        assertEquals("getLoginMethods", JsonPath.read(docs, methods + ".operationId"));
        assertEquals(List.of("accounts"), JsonPath.read(docs, methods + ".tags"));
        assertEquals(Set.of("200", "500"),
                JsonPath.<Map<String, Object>>read(docs, methods + ".responses").keySet());
        assertEquals(schemas + "LoginMethodsResponse", JsonPath.read(docs, methods + ".responses['200']" + json));
        assertEquals(schemas + "ApiErrorResponse", JsonPath.read(docs, methods + ".responses['500']" + json));
        assertEquals(List.of("google"),
                JsonPath.read(docs, "$.components.schemas.LoginMethodsResponse.required"));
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
        Set<String> modules = Set.of("problems", "game-configurations", "live-sessions", "gameplay", "accounts");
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
                .andExpect(jsonPath("$.paths['/api/accounts'].post.tags[0]").value("accounts"))
                .andExpect(jsonPath("$.paths['/api/sessions'].post.tags[0]").value("live-sessions"))
                .andExpect(jsonPath("$.paths['/api/seats'].post.tags[0]").value("live-sessions"))
                .andExpect(jsonPath("$.paths['/api/sessions/{sessionId}/players'].get.tags[0]").value("live-sessions"))
                .andExpect(jsonPath("$.paths['/api/game-configurations'].get.tags[0]").value("game-configurations"))
                .andExpect(jsonPath("$.paths['/api/problem-previews'].post.tags[0]").value("problems"))
                .andExpect(jsonPath("$.paths['/api/problems/{id}'].get.tags[0]").value("problems"))
                .andExpect(jsonPath("$.paths['/api/seats/me/rounds/{roundNumber}/attempt'].get.tags[0]")
                        .value("gameplay"));
    }

    /**
     * The player's attempt in a round: the read and the six actions, under
     * the gameplay tag. Like the lobby, the seat cookie is never a documented
     * parameter, and no schema names the participant.
     */
    @Test
    void documentsThePlayersAttemptWithoutExposingTheSeatCookie() throws Exception {
        String docs = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String attempt = "$.paths['/api/seats/me/rounds/{roundNumber}/attempt']";
        String json = ".content['application/json'].schema['$ref']";
        String schemas = "#/components/schemas/";
        record Operation(String path, String id, String request, String response) {
        }
        List<Operation> operations = List.of(
                new Operation(attempt + ".get", "getMyAttempt", null, "PlayerAttemptResponse"),
                new Operation(attempt.replace("attempt']", "attempt/moves']") + ".post", "submitMyMove",
                        "SubmitMoveRequest", "AttemptReplyResponse"),
                new Operation(attempt.replace("attempt']", "attempt/undo']") + ".post", "undoMyMove",
                        "HistoryActionRequest", "AttemptReplyResponse"),
                new Operation(attempt.replace("attempt']", "attempt/redo']") + ".post", "redoMyMove",
                        "HistoryActionRequest", "AttemptReplyResponse"),
                new Operation(attempt.replace("attempt']", "attempt/move-to-step']") + ".post",
                        "moveMyAttemptToStep", "MoveToStepRequest", "AttemptReplyResponse"),
                new Operation(attempt.replace("attempt']", "attempt/restart']") + ".post", "restartMyAttempt",
                        "HistoryActionRequest", "AttemptReplyResponse"),
                new Operation(attempt.replace("attempt']", "attempt/final-answer']") + ".post",
                        "submitMyFinalAnswer", "FinalAnswerRequest", "FinalAnswerReplyResponse"));

        for (Operation operation : operations) {
            String path = operation.path();
            assertEquals(operation.id(), JsonPath.read(docs, path + ".operationId"));
            assertEquals(List.of("gameplay"), JsonPath.read(docs, path + ".tags"));
            assertEquals(schemas + operation.response(), JsonPath.read(docs, path + ".responses['200']" + json));
            if (operation.request() != null) {
                assertEquals(schemas + operation.request(), JsonPath.read(docs, path + ".requestBody" + json));
            }
            for (String code : List.of("400", "401", "404", "409", "500")) {
                assertEquals(schemas + "ApiErrorResponse", JsonPath.read(docs, path + ".responses['" + code + "']"
                        + json), path + " " + code);
            }
            assertEquals(List.of("roundNumber"), JsonPath.read(docs, path + ".parameters[*].name"));
        }
        assertEquals(List.of(), JsonPath.read(docs, "$.paths..parameters[?(@.in == 'cookie')]"));

        String components = "$.components.schemas.";
        assertEquals(schemas + "Graph", JsonPath.read(docs, components + "PlayerAttemptResponse.properties.graph['$ref']"));
        assertEquals(Set.of("revision", "status", "mode", "graph", "snapshot", "history",
                "incorrectFinalSubmissions", "penaltiesEnabled"),
                Set.copyOf(JsonPath.<List<String>>read(docs, components + "PlayerAttemptResponse.required")));
        assertEquals("date-time",
                JsonPath.read(docs, components + "PlayerAttemptResponse.properties.finishedAt.format"));
        Map<String, Object> properties = JsonPath.read(docs, components + "PlayerAttemptResponse.properties");
        assertEquals(Set.of("revision", "status", "mode", "head", "graph", "snapshot", "history",
                "incorrectFinalSubmissions", "finishedAt", "penaltiesEnabled"), properties.keySet(),
                "no participant, round, or seat token, and nothing about whether a move is right (FR-075)");
        assertEquals(Set.of("clientActionId", "expectedRevision", "move"),
                Set.copyOf(JsonPath.<List<String>>read(docs, components + "SubmitMoveRequest.required")));
        assertEquals("uuid", JsonPath.read(docs, components + "HistoryActionRequest.properties.clientActionId.format"));
        assertEquals(List.of("FORWARD", "BACKWARD"),
                JsonPath.read(docs, components + "ResidualEdgeRequest.properties.direction.enum"));
        assertEquals(List.of("MOVES", "FLOW", "CUT"),
                JsonPath.read(docs, components + "FinalAnswerReplyResponse.properties.failure.enum"));
    }
}
