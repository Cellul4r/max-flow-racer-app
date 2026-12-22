package io.github.cellul4r.max_flow_racer.problem.presentation;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import io.github.cellul4r.max_flow_racer.problem.application.GetProblemUseCase;
import io.github.cellul4r.max_flow_racer.problem.application.InvalidProblemRequestException;
import io.github.cellul4r.max_flow_racer.problem.application.ProblemNotFoundException;
import io.github.cellul4r.max_flow_racer.problem.domain.SavedProblem;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.Edge;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiExceptionHandler;

/**
 * HTTP behaviour only: the use case is a mock, so ownership and ID rules are
 * covered by GetProblemUseCaseTest. X-Owner-Id is a temporary stand-in for
 * host authentication (FR-006).
 */
@WebMvcTest(ProblemController.class)
@Import({ApiExceptionHandler.class, ProblemExceptionHandler.class})
class ProblemControllerTest {

    private static final String URL = "/api/problems";
    private static final String OWNER_HEADER = "X-Owner-Id";
    private static final long OWNER = 7;
    private static final Instant CREATED = Instant.parse("2026-11-30T09:15:30.123456Z");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private GetProblemUseCase useCase;

    @Test
    void getReturnsTheOwnedProblemWithExactlyThePublicFields() throws Exception {
        when(useCase.execute(OWNER, 15)).thenReturn(problem(15));

        mvc.perform(get(URL + "/15").header(OWNER_HEADER, OWNER))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(6))
                .andExpect(jsonPath("$.id").value(15))
                .andExpect(jsonPath("$.difficulty").value("HARD"))
                .andExpect(jsonPath("$.requestedSeed").value("-9223372036854775808"))
                .andExpect(jsonPath("$.generatorVersion").value("dag-v1"))
                .andExpect(jsonPath("$.createdAt").value("2026-11-30T09:15:30.123456Z"))
                .andExpect(jsonPath("$.ownerId").doesNotExist())
                .andExpect(jsonPath("$.referenceMaxFlow").doesNotExist())
                .andExpect(jsonPath("$.graph.length()").value(4))
                .andExpect(jsonPath("$.graph.nodes[*].id").value(contains(30, 10, 20)))
                .andExpect(jsonPath("$.graph.nodes[*].label").value(contains("30", "S", "T")))
                .andExpect(jsonPath("$.graph.edges[*].id").value(contains(5, 2, 9)))
                .andExpect(jsonPath("$.graph.edges[0].length()").value(4))
                .andExpect(jsonPath("$.graph.edges[0].from").value(10))
                .andExpect(jsonPath("$.graph.edges[0].to").value(30))
                .andExpect(jsonPath("$.graph.edges[*].capacity").value(contains(4, 3, 2)))
                .andExpect(jsonPath("$.graph.source").value(10))
                .andExpect(jsonPath("$.graph.sink").value(20));
        verify(useCase).execute(OWNER, 15);
    }

    @Test
    void reportsMissingAndUnownedProblemsAs404() throws Exception {
        when(useCase.execute(OWNER, 15)).thenThrow(new ProblemNotFoundException());

        mvc.perform(get(URL + "/15").header(OWNER_HEADER, OWNER))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").value("Problem not found"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "Owner ID must be positive", "Problem ID must be positive" })
    void reportsIdsRejectedByTheUseCaseAs400(String message) throws Exception {
        when(useCase.execute(OWNER, 15)).thenThrow(new InvalidProblemRequestException(message));

        mvc.perform(get(URL + "/15").header(OWNER_HEADER, OWNER))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").value(message));
    }

    @Test
    void requiresTheOwnerHeader() throws Exception {
        mvc.perform(get(URL + "/15"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").value(containsString(OWNER_HEADER)));
        verifyNoInteractions(useCase);
    }

    @Test
    void rejectsANonNumericOwnerHeader() throws Exception {
        mvc.perform(get(URL + "/15").header(OWNER_HEADER, "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").isNotEmpty());
        verifyNoInteractions(useCase);
    }

    @Test
    void rejectsANonNumericProblemId() throws Exception {
        mvc.perform(get(URL + "/abc").header(OWNER_HEADER, OWNER))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").isNotEmpty());
        verifyNoInteractions(useCase);
    }

    @Test
    void hidesUnexpectedFailuresBehindAGeneric500() throws Exception {
        when(useCase.execute(OWNER, 15)).thenThrow(new IllegalStateException("private internal detail"));

        mvc.perform(get(URL + "/15").header(OWNER_HEADER, OWNER))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").value("An unexpected server error occurred."))
                .andExpect(content().string(not(containsString("private internal detail"))));
    }

    @Test
    void rejectsANullUseCase() {
        assertThrows(IllegalArgumentException.class, () -> new ProblemController(null));
    }

    /** The source is not the first node, so labels must come from the terminals, not from list position. */
    private static SavedProblem problem(long id) {
        NodeId source = new NodeId(10);
        NodeId sink = new NodeId(20);
        NodeId inner = new NodeId(30);
        FlowNetwork graph = new FlowNetwork(
                List.of(inner, source, sink),
                List.of(
                        new Edge(new EdgeId(5), source, inner, 4),
                        new Edge(new EdgeId(2), inner, sink, 3),
                        new Edge(new EdgeId(9), source, sink, 2)),
                source,
                sink);
        return new SavedProblem(id, Difficulty.HARD, Long.MIN_VALUE, "dag-v1", CREATED, graph);
    }
}
