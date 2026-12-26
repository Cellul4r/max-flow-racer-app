package io.github.cellul4r.max_flow_racer.account.presentation;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import io.github.cellul4r.max_flow_racer.account.application.LogInUseCase;
import io.github.cellul4r.max_flow_racer.account.application.error.PasswordHasherBusyException;
import io.github.cellul4r.max_flow_racer.account.application.error.WrongLoginException;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiExceptionHandler;

/** Web layer only: the use case and the login session are mocks. {@code LoginApiIntegrationTest} logs in for real. */
@WebMvcTest(LoginController.class)
@Import({ApiExceptionHandler.class, AccountExceptionHandler.class})
class LoginControllerTest {
    private static final Account ANN = new Account(990_002, Email.of("ann@school.com"),
            Instant.parse("2026-12-26T10:00:00Z"));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private LogInUseCase logIn;

    @MockitoBean
    private LoginSession session;

    @Test
    void theRightPasswordStartsALoginAndAnswersTheEmail() throws Exception {
        when(logIn.execute("Ann@School.com", "blue-river7")).thenReturn(ANN);

        postLogin("{\"email\": \"Ann@School.com\", \"password\": \"blue-river7\"}")
                .andExpect(status().isOk())
                .andExpect(content().json("{\"email\": \"ann@school.com\"}", JsonCompareMode.STRICT));

        verify(session).start(eq(990_002L), any(), any());
    }

    /** Under no field, because the answer never says which of the two is wrong. */
    @Test
    void aWrongLoginAnswers401AndStartsNone() throws Exception {
        when(logIn.execute("ann@school.com", "blue-river8")).thenThrow(new WrongLoginException());

        postLogin("{\"email\": \"ann@school.com\", \"password\": \"blue-river8\"}")
                .andExpect(status().isUnauthorized())
                .andExpect(content().json("{\"message\": \"Wrong email or password. Please try again.\"}",
                        JsonCompareMode.STRICT));

        verifyNoInteractions(session);
    }

    /** A missing input reaches the use case as null, which is a wrong login like any other. */
    @Test
    void aMissingPasswordIsAWrongLogin() throws Exception {
        when(logIn.execute("ann@school.com", null)).thenThrow(new WrongLoginException());

        postLogin("{\"email\": \"ann@school.com\"}").andExpect(status().isUnauthorized());
    }

    @Test
    void tooManyPeopleAtOnceAnswers503AndStartsNone() throws Exception {
        when(logIn.execute("ann@school.com", "blue-river7")).thenThrow(new PasswordHasherBusyException());

        postLogin("{\"email\": \"ann@school.com\", \"password\": \"blue-river7\"}")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").isNotEmpty());

        verifyNoInteractions(session);
    }

    /** A form on another site can only send form or text content, never JSON. */
    @Test
    void onlyJsonCanLogIn() throws Exception {
        mvc.perform(post("/api/login").contentType(MediaType.TEXT_PLAIN)
                        .content("{\"email\": \"ann@school.com\", \"password\": \"blue-river7\"}"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void loggingOutEndsTheLogin() throws Exception {
        mvc.perform(post("/api/logout")).andExpect(status().isNoContent()).andExpect(content().string(""));

        verify(session).end(any());
    }

    @Test
    void needsTheUseCaseAndTheSession() {
        assertThrows(IllegalArgumentException.class, () -> new LoginController(null, mock(LoginSession.class)));
        assertThrows(IllegalArgumentException.class, () -> new LoginController(mock(LogInUseCase.class), null));
    }

    private ResultActions postLogin(String body) throws Exception {
        return mvc.perform(post("/api/login").contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
