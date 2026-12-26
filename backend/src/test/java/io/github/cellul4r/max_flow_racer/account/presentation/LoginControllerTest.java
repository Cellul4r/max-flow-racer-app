package io.github.cellul4r.max_flow_racer.account.presentation;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import io.github.cellul4r.max_flow_racer.account.application.GetAccountUseCase;
import io.github.cellul4r.max_flow_racer.account.application.LogInUseCase;
import io.github.cellul4r.max_flow_racer.account.application.error.NotLoggedInException;
import io.github.cellul4r.max_flow_racer.account.application.error.PasswordHasherBusyException;
import io.github.cellul4r.max_flow_racer.account.application.error.WrongLoginException;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.AccountDetails;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.LoginLifetime;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiExceptionHandler;

/** Web layer only: the use cases and the login session are mocks. {@code LoginApiIntegrationTest} logs in for real. */
@WebMvcTest(LoginController.class)
@Import({ApiExceptionHandler.class, AccountExceptionHandler.class})
class LoginControllerTest {
    private static final Account ANN = new Account(990_002, Email.of("ann@school.com"),
            Instant.parse("2026-12-25T10:00:00Z"), true);
    private static final LoginLifetime LOGIN = new LoginLifetime(Instant.parse("2026-12-26T08:00:00Z"), false);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private LogInUseCase logIn;

    @MockitoBean
    private GetAccountUseCase getAccount;

    @MockitoBean
    private LoginSession session;

    @TestConfiguration
    static class TenToFour {
        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-12-26T15:50:00Z"), ZoneOffset.UTC);
        }

        @Bean
        GoogleLogin googleLogin() {
            return GoogleLogin.off();
        }
    }

    @Test
    void theRightPasswordStartsALoginAndAnswersUntilWhen() throws Exception {
        when(logIn.execute("Ann@School.com", "blue-river7")).thenReturn(ANN);
        when(session.start(eq(990_002L), any(), any())).thenReturn(LOGIN);

        postLogin("{\"email\": \"Ann@School.com\", \"password\": \"blue-river7\"}")
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"email": "ann@school.com", "emailConfirmed": true, "hasPassword": true,
                         "loginEndsAt": "2026-12-26T16:00:00Z", "canExtend": true,
                         "serverTime": "2026-12-26T15:50:00Z"}
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void whoeverIsLoggedInGetsTheirEmailAndUntilWhen() throws Exception {
        when(getAccount.execute(990_002)).thenReturn(new AccountDetails(ANN, true));
        when(session.lifetimeOf(any())).thenReturn(LOGIN);

        mvc.perform(get("/api/accounts/me").principal(() -> "990002"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"email": "ann@school.com", "emailConfirmed": true, "hasPassword": true,
                         "loginEndsAt": "2026-12-26T16:00:00Z", "canExtend": true,
                         "serverTime": "2026-12-26T15:50:00Z"}
                        """, JsonCompareMode.STRICT));
    }

    /** They came with Google, so the page offers to choose a password instead of changing it. */
    @Test
    void theAnswerSaysWhenThereIsNoPassword() throws Exception {
        when(getAccount.execute(990_002)).thenReturn(new AccountDetails(ANN, false));
        when(session.lifetimeOf(any())).thenReturn(LOGIN);

        mvc.perform(get("/api/accounts/me").principal(() -> "990002"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.hasPassword").value(false));
    }

    @Test
    void theLoginPageLearnsWhichWaysThereAre() throws Exception {
        mvc.perform(get("/api/login/methods"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"google\": false}", JsonCompareMode.STRICT));
    }

    @Test
    void extendingAnswersTheNewEnd() throws Exception {
        when(getAccount.execute(990_002)).thenReturn(new AccountDetails(ANN, true));
        when(session.extend(any())).thenReturn(LOGIN.extend());

        mvc.perform(post("/api/login/extend").principal(() -> "990002"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"email": "ann@school.com", "emailConfirmed": true, "hasPassword": true,
                         "loginEndsAt": "2026-12-26T18:00:00Z", "canExtend": false,
                         "serverTime": "2026-12-26T15:50:00Z"}
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void aLoginWithoutAnAccountAnswers401() throws Exception {
        when(getAccount.execute(990_003)).thenThrow(new NotLoggedInException());

        for (var request : List.of(get("/api/accounts/me"), post("/api/login/extend"))) {
            mvc.perform(request.principal(() -> "990003"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(content().json("{\"message\": \"Please log in first.\"}", JsonCompareMode.STRICT));
        }
        verify(session, never()).extend(any());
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
    void needsAllItsParts() {
        Clock clock = Clock.systemUTC();
        GoogleLogin google = GoogleLogin.off();
        for (Executable incomplete : List.<Executable>of(
                () -> new LoginController(null, getAccount, session, google, clock),
                () -> new LoginController(logIn, null, session, google, clock),
                () -> new LoginController(logIn, getAccount, null, google, clock),
                () -> new LoginController(logIn, getAccount, session, null, clock),
                () -> new LoginController(logIn, getAccount, session, google, null))) {
            assertThrows(IllegalArgumentException.class, incomplete);
        }
    }

    private ResultActions postLogin(String body) throws Exception {
        return mvc.perform(post("/api/login").contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
