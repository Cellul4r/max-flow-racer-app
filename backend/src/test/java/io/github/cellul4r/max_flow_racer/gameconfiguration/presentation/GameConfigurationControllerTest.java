package io.github.cellul4r.max_flow_racer.gameconfiguration.presentation;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.CreateGameConfigurationUseCase;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.DeleteGameConfigurationUseCase;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.ExistingProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.PreviewProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.RoundInput;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationConflictException;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationNotFoundException;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GetGameConfigurationUseCase;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.ListGameConfigurationsUseCase;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.UpdateGameConfigurationUseCase;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameSettings;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.InvalidGameConfigurationException;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundSchedule;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiExceptionHandler;

/**
 * HTTP behaviour only: the use cases are mocks, so ownership and ID rules are
 * covered by the use case tests. X-Owner-Id is a temporary stand-in for host
 * authentication (FR-006).
 */
@WebMvcTest(GameConfigurationController.class)
@Import({ApiExceptionHandler.class, GameConfigurationExceptionHandler.class})
class GameConfigurationControllerTest {

    private static final String URL = "/api/game-configurations";
    private static final String OWNER_HEADER = "X-Owner-Id";
    private static final long OWNER = 7;
    private static final Instant CREATED = Instant.parse("2026-11-08T11:00:00Z");
    private static final Instant UPDATED = Instant.parse("2026-11-08T12:30:00Z");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ListGameConfigurationsUseCase list;

    @MockitoBean
    private GetGameConfigurationUseCase get;

    @MockitoBean
    private CreateGameConfigurationUseCase create;

    @MockitoBean
    private UpdateGameConfigurationUseCase update;

    @MockitoBean
    private DeleteGameConfigurationUseCase deleteUseCase;

    @Test
    void getReturnsTheOwnedConfigurationWithExactlyThePublicFields() throws Exception {
        when(get.execute(OWNER, 42)).thenReturn(configuration(42, "Week 3 practice"));

        mvc.perform(get(URL + "/42").header(OWNER_HEADER, OWNER))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(11))
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.revision").value(3))
                .andExpect(jsonPath("$.title").value("Week 3 quiz"))
                .andExpect(jsonPath("$.description").value("Week 3 practice"))
                .andExpect(jsonPath("$.difficulty").value("MEDIUM"))
                .andExpect(jsonPath("$.mode").value("CHALLENGE"))
                .andExpect(jsonPath("$.penaltiesEnabled").value(true))
                .andExpect(jsonPath("$.spectatingEnabled").value(false))
                .andExpect(jsonPath("$.createdAt").value("2026-11-08T11:00:00Z"))
                .andExpect(jsonPath("$.updatedAt").value("2026-11-08T12:30:00Z"))
                .andExpect(jsonPath("$.rounds.length()").value(2))
                .andExpect(jsonPath("$.rounds[0].length()").value(3))
                .andExpect(jsonPath("$.rounds[0].roundNumber").value(1))
                .andExpect(jsonPath("$.rounds[0].timeLimitMinutes").value(5))
                .andExpect(jsonPath("$.rounds[0].problemId").value(100))
                .andExpect(jsonPath("$.rounds[1].roundNumber").value(2))
                .andExpect(jsonPath("$.rounds[1].timeLimitMinutes").value(8))
                .andExpect(jsonPath("$.rounds[1].problemId").value(101))
                .andExpect(jsonPath("$.ownerId").doesNotExist());
        verify(get).execute(OWNER, 42);
    }

    @Test
    void getKeepsAMissingDescriptionAsNull() throws Exception {
        when(get.execute(OWNER, 42)).thenReturn(configuration(42, null));

        mvc.perform(get(URL + "/42").header(OWNER_HEADER, OWNER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(11))
                .andExpect(jsonPath("$.description").isEmpty());
    }

    @Test
    void getReportsMissingAndUnownedConfigurationsAs404() throws Exception {
        when(get.execute(OWNER, 42)).thenThrow(new GameConfigurationNotFoundException());

        mvc.perform(get(URL + "/42").header(OWNER_HEADER, OWNER))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").value("Game configuration not found"));
    }

    @Test
    void getReportsIdsRejectedByTheUseCaseAs400() throws Exception {
        when(get.execute(0, 42)).thenThrow(new InvalidGameConfigurationException("Owner ID must be positive"));

        mvc.perform(get(URL + "/42").header(OWNER_HEADER, 0))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").value("Owner ID must be positive"));
    }

    @Test
    void getRequiresTheOwnerHeader() throws Exception {
        mvc.perform(get(URL + "/42"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").value(containsString(OWNER_HEADER)));
        verifyNoInteractions(get);
    }

    @Test
    void getRejectsANonNumericOwnerHeader() throws Exception {
        mvc.perform(get(URL + "/42").header(OWNER_HEADER, "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").isNotEmpty());
        verifyNoInteractions(get);
    }

    @Test
    void getRejectsANonNumericConfigurationId() throws Exception {
        mvc.perform(get(URL + "/abc").header(OWNER_HEADER, OWNER))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").isNotEmpty());
        verifyNoInteractions(get);
    }

    @Test
    void getHidesUnexpectedFailuresBehindAGeneric500() throws Exception {
        when(get.execute(OWNER, 42)).thenThrow(new IllegalStateException("private internal detail"));

        mvc.perform(get(URL + "/42").header(OWNER_HEADER, OWNER))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").value("An unexpected server error occurred."))
                .andExpect(content().string(not(containsString("private internal detail"))));
    }

    @Test
    void listReturnsTheOwnersConfigurationsInUseCaseOrder() throws Exception {
        when(list.execute(OWNER)).thenReturn(List.of(configuration(42, "first"), configuration(43, "second")));

        mvc.perform(get(URL).header(OWNER_HEADER, OWNER))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].length()").value(11))
                .andExpect(jsonPath("$[0].id").value(42))
                .andExpect(jsonPath("$[0].description").value("first"))
                .andExpect(jsonPath("$[0].rounds[1].problemId").value(101))
                .andExpect(jsonPath("$[0].ownerId").doesNotExist())
                .andExpect(jsonPath("$[1].id").value(43))
                .andExpect(jsonPath("$[1].description").value("second"));
        verify(list).execute(OWNER);
    }

    @Test
    void listReturnsAnEmptyArrayWhenTheOwnerHasNoConfigurations() throws Exception {
        when(list.execute(OWNER)).thenReturn(List.of());

        mvc.perform(get(URL).header(OWNER_HEADER, OWNER))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void listReportsOwnersRejectedByTheUseCaseAs400() throws Exception {
        when(list.execute(-1)).thenThrow(new InvalidGameConfigurationException("Owner ID must be positive"));

        mvc.perform(get(URL).header(OWNER_HEADER, -1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").value("Owner ID must be positive"));
    }

    @Test
    void listRequiresTheOwnerHeader() throws Exception {
        mvc.perform(get(URL))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").value(containsString(OWNER_HEADER)));
        verifyNoInteractions(list);
    }

    @Test
    void createPassesTheOwnerAndTranslatedCommandAndAnswers201WithLocation() throws Exception {
        when(create.execute(anyLong(), any())).thenReturn(configuration(55, "Practice"));

        mvc.perform(post(URL).header(OWNER_HEADER, OWNER).contentType(MediaType.APPLICATION_JSON).content("""
                        {
                          "title": "Week 3 quiz", "description": "Practice",
                          "difficulty": "MEDIUM", "mode": "CHALLENGE",
                          "penaltiesEnabled": true, "spectatingEnabled": false,
                          "rounds": [
                            { "roundNumber": 1, "timeLimitMinutes": 5,
                              "problem": { "type": "PREVIEW", "requestedSeed": "-9223372036854775808",
                                           "generatorVersion": "dag-v1" } },
                            { "roundNumber": 2, "timeLimitMinutes": 8,
                              "problem": { "type": "EXISTING", "problemId": 77 } }
                          ]
                        }
                        """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/game-configurations/55")))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(11))
                .andExpect(jsonPath("$.id").value(55))
                .andExpect(jsonPath("$.rounds[1].problemId").value(101))
                .andExpect(jsonPath("$.ownerId").doesNotExist());

        var command = ArgumentCaptor.forClass(GameConfigurationCommand.class);
        verify(create).execute(eq(OWNER), command.capture());
        assertEquals(new GameConfigurationCommand("Week 3 quiz", "Practice", Difficulty.MEDIUM, GameMode.CHALLENGE,
                true, false, List.of(
                        new RoundInput(1, 5, new PreviewProblem(Long.MIN_VALUE, "dag-v1")),
                        new RoundInput(2, 8, new ExistingProblem(77)))), command.getValue());
    }

    /** A rule the host broke names its field, so the editor can show the sentence under that input. */
    @Test
    void createReportsBusinessRulesRejectedByTheUseCaseAs400UnderTheirField() throws Exception {
        when(create.execute(anyLong(), any())).thenThrow(InvalidGameConfigurationException.inField(
                "rounds[1].problem", "This round needs a new problem. Regenerate it."));

        postCreate(validBody())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("This round needs a new problem. Regenerate it."))
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value("rounds[1].problem"))
                .andExpect(jsonPath("$.errors[0].message").value("This round needs a new problem. Regenerate it."));
    }

    @Test
    void createReportsEveryMissingTopLevelFieldWithoutCallingTheUseCase() throws Exception {
        postCreate("{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("One or more request fields are invalid."))
                .andExpect(jsonPath("$.errors[*].field").value(containsInAnyOrder(
                        "title", "difficulty", "mode", "penaltiesEnabled", "spectatingEnabled", "rounds")));
        verifyNoInteractions(create);
    }

    @Test
    void createReportsMissingRoundFieldsAndNullRoundsWithTheirPaths() throws Exception {
        postCreate(validBody().replace(ROUNDS, "[ {}, null ]"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(containsInAnyOrder(
                        "rounds[0].roundNumber", "rounds[0].timeLimitMinutes", "rounds[0].problem", "rounds[1]")));
        verifyNoInteractions(create);
    }

    @Test
    void createReportsMissingProblemSelectionFieldsWithTheirPaths() throws Exception {
        postCreate(validBody().replace(ROUNDS, """
                [ { "roundNumber": 1, "timeLimitMinutes": 5, "problem": { "type": "PREVIEW" } },
                  { "roundNumber": 2, "timeLimitMinutes": 5, "problem": { "type": "EXISTING" } } ]
                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(containsInAnyOrder(
                        "rounds[0].problem.requestedSeed", "rounds[0].problem.generatorVersion",
                        "rounds[1].problem.problemId")));
        verifyNoInteractions(create);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{ \"requestedSeed\": \"1\", \"generatorVersion\": \"dag-v1\" }",
            "{ \"type\": \"RANDOM\", \"requestedSeed\": \"1\", \"generatorVersion\": \"dag-v1\" }"})
    void createReportsAMissingOrUnknownProblemTypeAtItsPathWithTheAllowedTypes(String problem) throws Exception {
        postCreate(validBody().replace(PROBLEM, problem))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("One or more request fields are invalid."))
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value("rounds[0].problem.type"))
                .andExpect(jsonPath("$.errors[0].message").value("Must be one of: PREVIEW, EXISTING."));
        verifyNoInteractions(create);
    }

    @Test
    void createRejectsASeedThatIsNotA64BitIntegerWithoutCallingTheUseCase() throws Exception {
        postCreate(validBody().replace("\"requestedSeed\": \"42\"", "\"requestedSeed\": \"9223372036854775808\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").value("Requested seed must be a signed 64-bit integer"));
        verifyNoInteractions(create);
    }

    @Test
    void createRejectsAnUnknownModeWithTheAllowedValues() throws Exception {
        postCreate(validBody().replace("\"GUIDED\"", "\"RACE\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("mode"))
                .andExpect(jsonPath("$.errors[0].message").value("Must be one of: GUIDED, CHALLENGE."));
        verifyNoInteractions(create);
    }

    @Test
    void createRequiresTheOwnerHeaderAndAJsonBody() throws Exception {
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(validBody()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString(OWNER_HEADER)));
        mvc.perform(post(URL).header(OWNER_HEADER, OWNER).contentType(MediaType.TEXT_PLAIN).content("title"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.length()").value(1));
        verifyNoInteractions(create);
    }

    @Test
    void createHidesUnexpectedFailuresBehindAGeneric500() throws Exception {
        when(create.execute(anyLong(), any())).thenThrow(new IllegalStateException("private generator failure"));

        postCreate(validBody())
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("An unexpected server error occurred."))
                .andExpect(content().string(not(containsString("private generator failure"))));
    }

    @Test
    void updatePassesOwnerIdRevisionAndTranslatedCommandAndAnswers200WithTheNewRevision() throws Exception {
        when(update.execute(anyLong(), anyLong(), anyLong(), any())).thenReturn(configuration(42, "Practice", 4));

        putUpdate(42, """
                        {
                          "expectedRevision": 3,
                          "configuration": {
                            "title": "Week 3 quiz", "description": "Practice",
                            "difficulty": "MEDIUM", "mode": "CHALLENGE",
                            "penaltiesEnabled": true, "spectatingEnabled": false,
                            "rounds": [
                              { "roundNumber": 1, "timeLimitMinutes": 5,
                                "problem": { "type": "EXISTING", "problemId": 100 } },
                              { "roundNumber": 2, "timeLimitMinutes": 8,
                                "problem": { "type": "PREVIEW", "requestedSeed": "-9223372036854775808",
                                             "generatorVersion": "dag-v1" } }
                            ]
                          }
                        }
                        """)
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(11))
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.revision").value(4))
                .andExpect(jsonPath("$.rounds[1].problemId").value(101))
                .andExpect(jsonPath("$.ownerId").doesNotExist());

        // Regenerating one round (FR-024): keep round 1 as EXISTING, send round 2 as a new PREVIEW.
        var command = ArgumentCaptor.forClass(GameConfigurationCommand.class);
        verify(update).execute(eq(OWNER), eq(42L), eq(3L), command.capture());
        assertEquals(new GameConfigurationCommand("Week 3 quiz", "Practice", Difficulty.MEDIUM, GameMode.CHALLENGE,
                true, false, List.of(
                        new RoundInput(1, 5, new ExistingProblem(100)),
                        new RoundInput(2, 8, new PreviewProblem(Long.MIN_VALUE, "dag-v1")))), command.getValue());
    }

    /** Optimistic concurrency: the client must reload instead of overwriting a newer revision. */
    @ParameterizedTest
    @ValueSource(strings = {"Game configuration revision has changed", "Game configuration revision is exhausted"})
    void updateReportsRevisionConflictsAs409(String message) throws Exception {
        when(update.execute(anyLong(), anyLong(), anyLong(), any()))
                .thenThrow(new GameConfigurationConflictException(message));

        putUpdate(42, validUpdateBody())
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").value(message));
    }

    @Test
    void updateReportsMissingAndUnownedConfigurationsAs404() throws Exception {
        when(update.execute(anyLong(), anyLong(), anyLong(), any())).thenThrow(new GameConfigurationNotFoundException());

        putUpdate(42, validUpdateBody())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").value("Game configuration not found"));
    }

    /** An update's body nests the configuration, so its field paths start with configuration. like bean validation's. */
    @Test
    void updateReportsBusinessRulesRejectedByTheUseCaseAs400UnderTheirFieldInTheConfiguration() throws Exception {
        when(update.execute(anyLong(), anyLong(), anyLong(), any())).thenThrow(
                InvalidGameConfigurationException.inField("title", "Enter a title."));

        putUpdate(42, validUpdateBody())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Enter a title."))
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value("configuration.title"))
                .andExpect(jsonPath("$.errors[0].message").value("Enter a title."));
    }

    @Test
    void updatePassesANegativeRevisionToTheUseCaseWhichRejectsIt() throws Exception {
        when(update.execute(eq(OWNER), eq(42L), eq(-1L), any()))
                .thenThrow(new InvalidGameConfigurationException("Expected revision must not be negative"));

        putUpdate(42, validUpdateBody().replace("\"expectedRevision\": 3", "\"expectedRevision\": -1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").value("Expected revision must not be negative"));
        verify(update).execute(eq(OWNER), eq(42L), eq(-1L), any());
    }

    @Test
    void updateReportsAMissingRevisionAndConfigurationWithoutCallingTheUseCase() throws Exception {
        putUpdate(42, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("One or more request fields are invalid."))
                .andExpect(jsonPath("$.errors[*].field").value(containsInAnyOrder("expectedRevision", "configuration")));
        verifyNoInteractions(update);
    }

    @Test
    void updateReportsNestedConfigurationFieldsWithTheirFullPaths() throws Exception {
        putUpdate(42, validUpdateBody().replace("\"title\": \"Game\", ", "").replace(ROUNDS, """
                [ { "roundNumber": 1, "problem": { "type": "PREVIEW", "generatorVersion": "dag-v1" } } ]
                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(containsInAnyOrder("configuration.title",
                        "configuration.rounds[0].timeLimitMinutes", "configuration.rounds[0].problem.requestedSeed")));
        verifyNoInteractions(update);
    }

    @Test
    void updateRejectsMalformedInputWithoutCallingTheUseCase() throws Exception {
        putUpdate(42, validUpdateBody().replace(PROBLEM, "{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("configuration.rounds[0].problem.type"))
                .andExpect(jsonPath("$.errors[0].message").value("Must be one of: PREVIEW, EXISTING."));
        putUpdate(42, validUpdateBody().replace("\"requestedSeed\": \"42\"",
                "\"requestedSeed\": \"9223372036854775808\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Requested seed must be a signed 64-bit integer"));
        putUpdate(42, validUpdateBody().replace("\"expectedRevision\": 3", "\"expectedRevision\": \"abc\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
        mvc.perform(put(URL + "/abc").header(OWNER_HEADER, OWNER).contentType(MediaType.APPLICATION_JSON)
                        .content(validUpdateBody()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.length()").value(1));
        verifyNoInteractions(update);
    }

    @Test
    void updateRequiresTheOwnerHeaderAndAJsonBody() throws Exception {
        mvc.perform(put(URL + "/42").contentType(MediaType.APPLICATION_JSON).content(validUpdateBody()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString(OWNER_HEADER)));
        mvc.perform(put(URL + "/42").header(OWNER_HEADER, OWNER).contentType(MediaType.TEXT_PLAIN).content("title"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.length()").value(1));
        verifyNoInteractions(update);
    }

    @Test
    void updateHidesUnexpectedFailuresBehindAGeneric500() throws Exception {
        when(update.execute(anyLong(), anyLong(), anyLong(), any()))
                .thenThrow(new IllegalStateException("private persistence failure"));

        putUpdate(42, validUpdateBody())
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("An unexpected server error occurred."))
                .andExpect(content().string(not(containsString("private persistence failure"))));
    }

    @Test
    void deleteByTheOwnerAnswers204WithNoBody() throws Exception {
        mvc.perform(delete(URL + "/42").header(OWNER_HEADER, OWNER))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        verify(deleteUseCase).execute(OWNER, 42);
    }

    /** Missing, someone else's, and already deleted all look the same, so ownership is not revealed. */
    @Test
    void deleteReportsAnAlreadyDeletedOrUnownedConfigurationAs404() throws Exception {
        doNothing().doThrow(new GameConfigurationNotFoundException()).when(deleteUseCase).execute(OWNER, 42);

        mvc.perform(delete(URL + "/42").header(OWNER_HEADER, OWNER)).andExpect(status().isNoContent());
        mvc.perform(delete(URL + "/42").header(OWNER_HEADER, OWNER))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").value("Game configuration not found"));
    }

    @Test
    void deletePassesARejectedIdToTheUseCaseAndAnswers400() throws Exception {
        doThrow(new InvalidGameConfigurationException("Configuration ID must be positive"))
                .when(deleteUseCase).execute(OWNER, 0);

        mvc.perform(delete(URL + "/0").header(OWNER_HEADER, OWNER))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").value("Configuration ID must be positive"));
        verify(deleteUseCase).execute(OWNER, 0);
    }

    @Test
    void deleteRequiresTheOwnerHeaderAndANumericId() throws Exception {
        mvc.perform(delete(URL + "/42"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").value(containsString(OWNER_HEADER)));
        mvc.perform(delete(URL + "/abc").header(OWNER_HEADER, OWNER))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").isNotEmpty());
        verifyNoInteractions(deleteUseCase);
    }

    @Test
    void deleteHidesUnexpectedFailuresBehindAGeneric500() throws Exception {
        doThrow(new IllegalStateException("private constraint failure")).when(deleteUseCase).execute(OWNER, 42);

        mvc.perform(delete(URL + "/42").header(OWNER_HEADER, OWNER))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("An unexpected server error occurred."))
                .andExpect(content().string(not(containsString("private constraint failure"))));
    }

    @Test
    void rejectsNullUseCases() {
        var listUseCase = mock(ListGameConfigurationsUseCase.class);
        var getUseCase = mock(GetGameConfigurationUseCase.class);
        var createUseCase = mock(CreateGameConfigurationUseCase.class);
        var updateUseCase = mock(UpdateGameConfigurationUseCase.class);
        var removeUseCase = mock(DeleteGameConfigurationUseCase.class);

        assertThrows(IllegalArgumentException.class,
                () -> new GameConfigurationController(null, getUseCase, createUseCase, updateUseCase, removeUseCase));
        assertThrows(IllegalArgumentException.class,
                () -> new GameConfigurationController(listUseCase, null, createUseCase, updateUseCase, removeUseCase));
        assertThrows(IllegalArgumentException.class,
                () -> new GameConfigurationController(listUseCase, getUseCase, null, updateUseCase, removeUseCase));
        assertThrows(IllegalArgumentException.class,
                () -> new GameConfigurationController(listUseCase, getUseCase, createUseCase, null, removeUseCase));
        assertThrows(IllegalArgumentException.class,
                () -> new GameConfigurationController(listUseCase, getUseCase, createUseCase, updateUseCase, null));
    }

    private static final String PROBLEM =
            "{ \"type\": \"PREVIEW\", \"requestedSeed\": \"42\", \"generatorVersion\": \"dag-v1\" }";
    private static final String ROUNDS = "[ { \"roundNumber\": 1, \"timeLimitMinutes\": 5, \"problem\": " + PROBLEM + " } ]";

    /** A structurally valid one-round Guided Mode request body. */
    private static String validBody() {
        return """
                { "title": "Game", "description": null, "difficulty": "EASY", "mode": "GUIDED",
                  "penaltiesEnabled": false, "spectatingEnabled": true, "rounds": %s }
                """.formatted(ROUNDS);
    }

    private ResultActions postCreate(String body) throws Exception {
        return mvc.perform(post(URL).header(OWNER_HEADER, OWNER).contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    /** A structurally valid update of the {@link #validBody()} configuration last read at revision 3. */
    private static String validUpdateBody() {
        return "{ \"expectedRevision\": 3, \"configuration\": " + validBody() + " }";
    }

    private ResultActions putUpdate(long id, String body) throws Exception {
        return mvc.perform(put(URL + "/" + id).header(OWNER_HEADER, OWNER).contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    /** A saved Challenge Mode configuration owned by {@link #OWNER} at revision 3 with two rounds. */
    private static GameConfiguration configuration(long id, String description) {
        return configuration(id, description, 3);
    }

    private static GameConfiguration configuration(long id, String description, long revision) {
        var settings = new GameSettings("Week 3 quiz", description, Difficulty.MEDIUM, GameMode.CHALLENGE,
                true, false);
        return new GameConfiguration(id, OWNER, settings, revision, CREATED, UPDATED,
                new RoundSchedule<>(List.of(new RoundConfiguration(id, 1, 100, 5),
                        new RoundConfiguration(id, 2, 101, 8))));
    }
}
