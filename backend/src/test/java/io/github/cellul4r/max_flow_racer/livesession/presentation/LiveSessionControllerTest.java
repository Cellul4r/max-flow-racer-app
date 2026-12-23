package io.github.cellul4r.max_flow_racer.livesession.presentation;

import static io.github.cellul4r.max_flow_racer.livesession.presentation.LiveSessionPresentationFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.presentation.LiveSessionPresentationFixtures.SERVER_TIME;
import static io.github.cellul4r.max_flow_racer.livesession.presentation.LiveSessionPresentationFixtures.session;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.util.OptionalLong;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import io.github.cellul4r.max_flow_racer.livesession.application.error.game.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.InvalidSessionRequestException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.JoinCodeUnavailableException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.LaunchConfigurationNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.game.GetGameSessionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.game.LaunchSessionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.host.EndGameByHostUseCase;
import io.github.cellul4r.max_flow_racer.livesession.presentation.LiveSessionPresentationFixtures.ServerClock;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiExceptionHandler;

/** Web layer only: the use cases are mocks, so no database or rules run here. */
@WebMvcTest(LiveSessionController.class)
@Import({ApiExceptionHandler.class, LiveSessionExceptionHandler.class, ServerClock.class})
class LiveSessionControllerTest {

    private static final String URL = "/api/sessions";
    private static final String OWNER_HEADER = "X-Owner-Id";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private LaunchSessionUseCase launch;

    @MockitoBean
    private GetGameSessionUseCase get;

    @MockitoBean
    private EndGameByHostUseCase end;

    // --- launch: success ---

    @Test
    void launchPassesTheHostAndConfigurationAndAnswers201WithLocationAndTheSession() throws Exception {
        when(launch.execute(HOST, 5)).thenReturn(session(9, OptionalLong.of(5)));

        expectSessionNine(postLaunch("{\"configurationId\": 5}")
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith(URL + "/9"))));
        verify(launch).execute(HOST, 5);
    }

    // --- get: success ---

    @Test
    void getReturnsTheHostsSessionWithExactlyThePublicFields() throws Exception {
        when(get.execute(HOST, 9)).thenReturn(session(9, OptionalLong.of(5)));

        expectSessionNine(mvc.perform(get(URL + "/9").header(OWNER_HEADER, HOST)).andExpect(status().isOk()));
        verify(get).execute(HOST, 9);
    }

    @Test
    void getShowsADeletedSourceConfigurationAsNull() throws Exception {
        when(get.execute(HOST, 9)).thenReturn(session(9, OptionalLong.empty()));

        mvc.perform(get(URL + "/9").header(OWNER_HEADER, HOST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(17))
                .andExpect(jsonPath("$.sourceConfigurationId").value(nullValue()));
    }

    // --- end: LS-8d ---

    @Test
    void endPassesTheHostAndSessionAndReturnsTheEndedGame() throws Exception {
        when(end.execute(HOST, 9)).thenReturn(session(9, OptionalLong.of(5)).closeByHost(SERVER_TIME));

        mvc.perform(post(URL + "/9/end").header(OWNER_HEADER, HOST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(17))
                .andExpect(jsonPath("$.state").value("FINISHED"))
                .andExpect(jsonPath("$.endReason").value("ENDED_BY_HOST"))
                .andExpect(jsonPath("$.openUntil").value(nullValue()))
                .andExpect(jsonPath("$.serverTime").value(SERVER_TIME.toString()));
        verify(end).execute(HOST, 9);
    }

    @Test
    void endReportsAMissingOrUnownedSessionAs404() throws Exception {
        when(end.execute(HOST, 9)).thenThrow(new GameSessionNotFoundException());

        mvc.perform(post(URL + "/9/end").header(OWNER_HEADER, HOST))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("We couldn't find that game session."));
    }

    @Test
    void endNeedsTheOwnerHeader() throws Exception {
        mvc.perform(post(URL + "/9/end"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString(OWNER_HEADER)));
        verifyNoInteractions(end);
    }

    // --- errors mapped by LiveSessionExceptionHandler ---

    @Test
    void launchReportsAMissingOrUnownedConfigurationAs404() throws Exception {
        when(launch.execute(HOST, 5)).thenThrow(new LaunchConfigurationNotFoundException());

        postLaunch("{\"configurationId\": 5}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").value("We couldn't find that game configuration."));
    }

    @Test
    void launchReportsNoFreeJoinCodeAs503() throws Exception {
        when(launch.execute(HOST, 5)).thenThrow(new JoinCodeUnavailableException());

        postLaunch("{\"configurationId\": 5}")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").value("We couldn't create a join code. Please try again."));
    }

    @Test
    void launchReportsIdsRejectedByTheUseCaseAs400() throws Exception {
        when(launch.execute(-1, 5)).thenThrow(new InvalidSessionRequestException("Host ID must be positive"));

        mvc.perform(post(URL).header(OWNER_HEADER, -1).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"configurationId\": 5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").value("Host ID must be positive"));
    }

    @Test
    void getReportsAMissingOrUnownedSessionAs404() throws Exception {
        when(get.execute(HOST, 9)).thenThrow(new GameSessionNotFoundException());

        mvc.perform(get(URL + "/9").header(OWNER_HEADER, HOST))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").value("We couldn't find that game session."));
    }

    @Test
    void getReportsIdsRejectedByTheUseCaseAs400() throws Exception {
        when(get.execute(HOST, 0)).thenThrow(new InvalidSessionRequestException("Session ID must be positive"));

        mvc.perform(get(URL + "/0").header(OWNER_HEADER, HOST))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Session ID must be positive"));
    }

    @Test
    void getHidesUnexpectedFailuresBehindAGeneric500() throws Exception {
        when(get.execute(HOST, 9)).thenThrow(new IllegalStateException("private internal detail"));

        mvc.perform(get(URL + "/9").header(OWNER_HEADER, HOST))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").value("An unexpected server error occurred."))
                .andExpect(content().string(not(containsString("private internal detail"))));
    }

    // --- structural checks, before any use case runs ---

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"configurationId\": null}", "{\"configurationId\": 0}",
            "{\"configurationId\": -3}"})
    void launchReportsAMissingOrNonPositiveConfigurationIdAsAFieldError(String body) throws Exception {
        postLaunch(body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("One or more request fields are invalid."))
                .andExpect(jsonPath("$.errors[*].field").value(containsInAnyOrder("configurationId")));
        verifyNoInteractions(launch);
    }

    @Test
    void launchRejectsANonNumericConfigurationIdAndAMissingBody() throws Exception {
        postLaunch("{\"configurationId\": \"abc\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
        mvc.perform(post(URL).header(OWNER_HEADER, HOST).contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(post(URL).header(OWNER_HEADER, HOST).contentType(MediaType.TEXT_PLAIN).content("5"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.length()").value(1));
        verifyNoInteractions(launch);
    }

    @Test
    void bothEndpointsRequireANumericOwnerHeader() throws Exception {
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("{\"configurationId\": 5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString(OWNER_HEADER)));
        mvc.perform(get(URL + "/9"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString(OWNER_HEADER)));
        mvc.perform(get(URL + "/9").header(OWNER_HEADER, "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get(URL + "/abc").header(OWNER_HEADER, HOST))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.length()").value(1));
        verifyNoInteractions(launch, get);
    }

    @Test
    void refusesMissingUseCases() {
        Clock clock = Clock.systemUTC();
        assertThrows(IllegalArgumentException.class, () -> new LiveSessionController(null, get, end, clock));
        assertThrows(IllegalArgumentException.class, () -> new LiveSessionController(launch, null, end, clock));
        assertThrows(IllegalArgumentException.class, () -> new LiveSessionController(launch, get, null, clock));
        assertThrows(IllegalArgumentException.class, () -> new LiveSessionController(launch, get, end, null));
    }

    private ResultActions postLaunch(String body) throws Exception {
        return mvc.perform(post(URL).header(OWNER_HEADER, HOST).contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    /** Session 9 from the fixtures: code 012345, source 5, two PENDING rounds. */
    private static void expectSessionNine(ResultActions result) throws Exception {
        result.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(17))
                .andExpect(jsonPath("$.id").value(9))
                .andExpect(jsonPath("$.joinCode").value("012345"))
                .andExpect(content().string(containsString("\"joinCode\":\"012345\"")))
                .andExpect(jsonPath("$.state").value("LOBBY"))
                .andExpect(jsonPath("$.sourceConfigurationId").value(5))
                .andExpect(jsonPath("$.title").value("Friday race"))
                .andExpect(jsonPath("$.description").value("Two rounds before lunch"))
                .andExpect(jsonPath("$.difficulty").value("MEDIUM"))
                .andExpect(jsonPath("$.mode").value("CHALLENGE"))
                .andExpect(jsonPath("$.penaltiesEnabled").value(true))
                .andExpect(jsonPath("$.spectatingEnabled").value(false))
                .andExpect(jsonPath("$.launchedAt").value("2026-12-04T09:30:00Z"))
                .andExpect(jsonPath("$.rounds.length()").value(2))
                .andExpect(jsonPath("$.hostAwaySince").value(nullValue()))
                .andExpect(jsonPath("$.closesAt").value(nullValue()))
                .andExpect(jsonPath("$.openUntil").value("2026-12-04T17:30:00Z"))
                .andExpect(jsonPath("$.endReason").value(nullValue()))
                .andExpect(jsonPath("$.serverTime").value(SERVER_TIME.toString()))
                .andExpect(jsonPath("$.rounds[0].length()").value(9))
                .andExpect(jsonPath("$.rounds[0].roundNumber").value(1))
                .andExpect(jsonPath("$.rounds[0].problemId").value(41))
                .andExpect(jsonPath("$.rounds[0].timeLimitMinutes").value(5))
                .andExpect(jsonPath("$.rounds[0].state").value("PENDING"))
                .andExpect(jsonPath("$.rounds[0].countdownStartedAt").value(nullValue()))
                .andExpect(jsonPath("$.rounds[0].endReason").value(nullValue()))
                .andExpect(jsonPath("$.rounds[1].roundNumber").value(2))
                .andExpect(jsonPath("$.rounds[1].problemId").value(42));
    }
}
