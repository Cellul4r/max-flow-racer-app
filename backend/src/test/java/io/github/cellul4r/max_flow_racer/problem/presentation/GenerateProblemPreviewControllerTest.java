package io.github.cellul4r.max_flow_racer.problem.presentation;

import io.github.cellul4r.max_flow_racer.problem.application.GenerateProblemPreviewUseCase;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GraphGenerator;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiExceptionHandler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(GenerateProblemPreviewController.class)
@Import(ApiExceptionHandler.class)
class GenerateProblemPreviewControllerTest {

    private static final String URL = "/api/problem-previews";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private GenerateProblemPreviewUseCase useCase;

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"difficulty\":null}"})
    void missingOrNullDifficultyReturnsFieldValidationErrors(String body) throws Exception {
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$.message").value("One or more request fields are invalid."))
                .andExpect(jsonPath("$.errors[0].length()").value(2))
                .andExpect(jsonPath("$.errors[0].field").value("difficulty"))
                .andExpect(jsonPath("$.errors[0].message").isNotEmpty());
        verifyNoInteractions(useCase);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{", "null", "{\"difficulty\":{}}", "{\"difficulty\":[]}"})
    void unreadableBodiesReturnGenericParsingErrors(String body) throws Exception {
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.message").value(
                        "Provide a JSON request body with valid syntax and field types."))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.errors").doesNotExist());
        verifyNoInteractions(useCase);
    }

    @ParameterizedTest
    @ValueSource(strings = {"UNKNOWN", "MEDIMUM", "easy", ""})
    void unsupportedDifficultyReturnsFieldErrorWithAllowedValues(String difficulty) throws Exception {
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"difficulty\":\"" + difficulty + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$.message").value("One or more request fields are invalid."))
                .andExpect(jsonPath("$.errors[0].length()").value(2))
                .andExpect(jsonPath("$.errors[0].field").value("difficulty"))
                .andExpect(jsonPath("$.errors[0].message").value("Must be one of: EASY, MEDIUM, HARD."));
        verifyNoInteractions(useCase);
    }

    @ParameterizedTest
    @EnumSource(Difficulty.class)
    void validDifficultyReturnsPreviewWithGeneratedSeedAndNoReferenceAnswers(Difficulty difficulty) throws Exception {
        var fixture = new GraphGenerator().generate(difficulty, 42);
        when(useCase.execute(eq(difficulty), anyLong())).thenAnswer(invocation ->
                new GenerateProblemPreviewUseCase.Result(fixture.graph(), difficulty,
                        invocation.getArgument(1), fixture.provenance().generatorVersion()));

        var response = mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"difficulty\":\"" + difficulty.name() + "\"}"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.difficulty").value(difficulty.name()))
                .andExpect(jsonPath("$.generatorVersion").value("dag-v1"))
                .andExpect(jsonPath("$.requestedSeed").isString())
                .andExpect(jsonPath("$.graph.source").value(1))
                .andExpect(jsonPath("$.graph.sink").value(difficulty.settings().nodeCount()))
                .andExpect(jsonPath("$.graph.nodes[0].label").value("S"))
                .andExpect(jsonPath("$.graph.edges[0].from").value(1))
                .andExpect(jsonPath("$.graph.edges[0].to").value(2))
                .andExpect(jsonPath("$.referenceAnalysis").doesNotExist())
                .andExpect(jsonPath("$.cancellationCertificate").doesNotExist());
        ArgumentCaptor<Long> seed = ArgumentCaptor.forClass(Long.class);
        verify(useCase).execute(eq(difficulty), seed.capture());
        response.andExpect(jsonPath("$.requestedSeed").value(Long.toString(seed.getValue())));
    }

    @Test
    void rejectsWrongHttpMethodAndContentType() throws Exception {
        mvc.perform(get(URL))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", containsString("POST")))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").isNotEmpty());
        mvc.perform(post(URL).contentType(MediaType.TEXT_PLAIN).content("EASY"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").isNotEmpty());
        verifyNoInteractions(useCase);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void unexpectedApplicationFailuresReturn500WithoutExposingInternalDetails(boolean illegalArgument)
            throws Exception {
        RuntimeException failure = illegalArgument
                ? new IllegalArgumentException("private internal constructor failure")
                : new IllegalStateException("private internal generation failure");
        when(useCase.execute(eq(Difficulty.EASY), anyLong())).thenThrow(failure);

        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"difficulty\":\"EASY\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.message").value("An unexpected server error occurred."))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.exception").doesNotExist())
                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    @Test
    void rejectsNullUseCase() {
        assertThrows(IllegalArgumentException.class, () -> new GenerateProblemPreviewController(null));
    }
}
