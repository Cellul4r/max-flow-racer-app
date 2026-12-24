package io.github.cellul4r.max_flow_racer.livesession.presentation;

import static io.github.cellul4r.max_flow_racer.livesession.presentation.LiveSessionPresentationFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.presentation.LiveSessionPresentationFixtures.SERVER_TIME;
import static io.github.cellul4r.max_flow_racer.livesession.presentation.LiveSessionPresentationFixtures.endedSession;
import static io.github.cellul4r.max_flow_racer.livesession.presentation.LiveSessionPresentationFixtures.startedSession;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import io.github.cellul4r.max_flow_racer.livesession.application.error.game.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.InvalidSessionRequestException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.round.RoundControlRefusedException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.round.RoundNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.round.EndRoundByHostUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.round.SkipCountdownUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.round.StartRoundUseCase;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundControlRefusal;
import io.github.cellul4r.max_flow_racer.livesession.presentation.LiveSessionPresentationFixtures.ServerClock;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiExceptionHandler;

/** Web layer only: the use case is a mock, so no database or rules run here. */
@WebMvcTest(RoundControlController.class)
@Import({ApiExceptionHandler.class, LiveSessionExceptionHandler.class, ServerClock.class})
class RoundControlControllerTest {
    private static final String OWNER_HEADER = "X-Owner-Id";
    private static final String START = "/api/sessions/9/rounds/1/start";
    private static final String SKIP = "/api/sessions/9/rounds/1/skip-countdown";
    private static final String END = "/api/sessions/9/rounds/1/end";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private StartRoundUseCase start;

    @MockitoBean
    private SkipCountdownUseCase skipCountdown;

    @MockitoBean
    private EndRoundByHostUseCase end;

    @Test
    void startingARoundAnswers200WithItsCountdownAndTheServerTime() throws Exception {
        when(start.execute(HOST, 9, 1)).thenReturn(startedSession(9));

        mvc.perform(post(START).header(OWNER_HEADER, HOST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(9))
                .andExpect(jsonPath("$.state").value("IN_ROUND"))
                .andExpect(jsonPath("$.serverTime").value("2026-12-04T10:00:00Z"))
                .andExpect(jsonPath("$.rounds[0].state").value("COUNTDOWN"))
                .andExpect(jsonPath("$.rounds[0].countdownStartedAt").value("2026-12-04T09:59:58Z"))
                .andExpect(jsonPath("$.rounds[0].startedAt").value("2026-12-04T10:00:03Z"))
                .andExpect(jsonPath("$.rounds[0].deadlineAt").value("2026-12-04T10:05:03Z"))
                .andExpect(jsonPath("$.rounds[0].endedAt").value(nullValue()))
                .andExpect(jsonPath("$.rounds[1].state").value("PENDING"));
    }

    @Test
    void anotherHostsOrAMissingGameAnswers404() throws Exception {
        when(start.execute(HOST, 9, 1)).thenThrow(new GameSessionNotFoundException());

        mvc.perform(post(START).header(OWNER_HEADER, HOST))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("We couldn't find that game session."));
    }

    @Test
    void aRoundTheGameDoesNotHaveAnswers404() throws Exception {
        when(start.execute(HOST, 9, 3)).thenThrow(new RoundNotFoundException());

        mvc.perform(post("/api/sessions/9/rounds/3/start").header(OWNER_HEADER, HOST))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("This game has no round with that number."));
    }

    @Test
    void aRefusedStartAnswers409WithItsSentence() throws Exception {
        when(start.execute(HOST, 9, 1)).thenThrow(new RoundControlRefusedException(RoundControlRefusal.NO_PLAYERS));

        mvc.perform(post(START).header(OWNER_HEADER, HOST))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$.message").value("Wait for at least one player to join."));
    }

    @Test
    void aNonPositiveRoundNumberAnswers400() throws Exception {
        when(start.execute(HOST, 9, 0)).thenThrow(new InvalidSessionRequestException("Round number must be positive"));

        mvc.perform(post("/api/sessions/9/rounds/0/start").header(OWNER_HEADER, HOST))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Round number must be positive"));
    }

    @Test
    void aMissingOrNonNumericHostSessionOrRoundAnswers400() throws Exception {
        mvc.perform(post(START)).andExpect(status().isBadRequest());
        mvc.perform(post(START).header(OWNER_HEADER, "abc")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/sessions/abc/rounds/1/start").header(OWNER_HEADER, HOST))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/sessions/9/rounds/first/start").header(OWNER_HEADER, HOST))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(start);
    }

    @Test
    void skippingTheCountdownAnswers200WithTheRoundStarted() throws Exception {
        when(skipCountdown.execute(HOST, 9, 1)).thenReturn(startedSession(9).skipCountdown(1, SERVER_TIME));

        mvc.perform(post(SKIP).header(OWNER_HEADER, HOST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("IN_ROUND"))
                .andExpect(jsonPath("$.serverTime").value("2026-12-04T10:00:00Z"))
                .andExpect(jsonPath("$.rounds[0].state").value("ACTIVE"))
                .andExpect(jsonPath("$.rounds[0].countdownStartedAt").value("2026-12-04T09:59:58Z"))
                .andExpect(jsonPath("$.rounds[0].startedAt").value("2026-12-04T10:00:00Z"))
                .andExpect(jsonPath("$.rounds[0].deadlineAt").value("2026-12-04T10:05:00Z"));
    }

    @Test
    void skippingNamesWhatIsWrongLikeTheOtherRoundButtons() throws Exception {
        when(skipCountdown.execute(HOST, 9, 1)).thenThrow(new GameSessionNotFoundException());
        when(skipCountdown.execute(HOST, 9, 2))
                .thenThrow(new RoundControlRefusedException(RoundControlRefusal.ROUND_NOT_STARTED));
        when(skipCountdown.execute(HOST, 9, 0))
                .thenThrow(new InvalidSessionRequestException("Round number must be positive"));

        mvc.perform(post(SKIP).header(OWNER_HEADER, HOST)).andExpect(status().isNotFound());
        mvc.perform(post("/api/sessions/9/rounds/2/skip-countdown").header(OWNER_HEADER, HOST))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("That round hasn't started yet."));
        mvc.perform(post("/api/sessions/9/rounds/0/skip-countdown").header(OWNER_HEADER, HOST))
                .andExpect(status().isBadRequest());
        mvc.perform(post(SKIP)).andExpect(status().isBadRequest());
    }

    @Test
    void endingARoundAnswers200WithItsEndAndTheServerTime() throws Exception {
        when(end.execute(HOST, 9, 1)).thenReturn(endedSession(9));

        mvc.perform(post(END).header(OWNER_HEADER, HOST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(9))
                .andExpect(jsonPath("$.state").value("BETWEEN_ROUNDS"))
                .andExpect(jsonPath("$.serverTime").value("2026-12-04T10:00:00Z"))
                .andExpect(jsonPath("$.rounds[0].state").value("ENDED"))
                .andExpect(jsonPath("$.rounds[0].endedAt").value("2026-12-04T10:00:00Z"))
                .andExpect(jsonPath("$.rounds[0].endReason").value("HOST"))
                .andExpect(jsonPath("$.rounds[1].state").value("PENDING"));
    }

    @Test
    void endingAnotherHostsOrAMissingGameOrRoundAnswers404() throws Exception {
        when(end.execute(HOST, 9, 1)).thenThrow(new GameSessionNotFoundException());
        when(end.execute(HOST, 9, 3)).thenThrow(new RoundNotFoundException());

        mvc.perform(post(END).header(OWNER_HEADER, HOST))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("We couldn't find that game session."));
        mvc.perform(post("/api/sessions/9/rounds/3/end").header(OWNER_HEADER, HOST))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("This game has no round with that number."));
    }

    @Test
    void endingARoundThatIsNotRunningAnswers409WithItsSentence() throws Exception {
        when(end.execute(HOST, 9, 1))
                .thenThrow(new RoundControlRefusedException(RoundControlRefusal.ROUND_ALREADY_ENDED));
        when(end.execute(HOST, 9, 2))
                .thenThrow(new RoundControlRefusedException(RoundControlRefusal.ROUND_NOT_STARTED));

        mvc.perform(post(END).header(OWNER_HEADER, HOST))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("That round has already ended."));
        mvc.perform(post("/api/sessions/9/rounds/2/end").header(OWNER_HEADER, HOST))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("That round hasn't started yet."));
    }

    @Test
    void endingWithAMissingOrInvalidHostSessionOrRoundAnswers400() throws Exception {
        when(end.execute(HOST, 9, 0)).thenThrow(new InvalidSessionRequestException("Round number must be positive"));

        mvc.perform(post("/api/sessions/9/rounds/0/end").header(OWNER_HEADER, HOST))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Round number must be positive"));
        mvc.perform(post(END)).andExpect(status().isBadRequest());
        mvc.perform(post("/api/sessions/abc/rounds/1/end").header(OWNER_HEADER, HOST))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/sessions/9/rounds/last/end").header(OWNER_HEADER, HOST))
                .andExpect(status().isBadRequest());
    }

    @Test
    void refusesAMissingUseCaseOrClock() {
        StartRoundUseCase startUseCase = mock(StartRoundUseCase.class);
        SkipCountdownUseCase skipUseCase = mock(SkipCountdownUseCase.class);
        EndRoundByHostUseCase endUseCase = mock(EndRoundByHostUseCase.class);
        Clock clock = Clock.systemUTC();

        assertThrows(IllegalArgumentException.class,
                () -> new RoundControlController(null, skipUseCase, endUseCase, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new RoundControlController(startUseCase, null, endUseCase, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new RoundControlController(startUseCase, skipUseCase, null, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new RoundControlController(startUseCase, skipUseCase, endUseCase, null));
    }
}
