package io.github.cellul4r.max_flow_racer.account.presentation;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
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

import io.github.cellul4r.max_flow_racer.account.application.ChangePasswordUseCase;
import io.github.cellul4r.max_flow_racer.account.application.error.InvalidNewPasswordException;
import io.github.cellul4r.max_flow_racer.account.application.error.PasswordHasherBusyException;
import io.github.cellul4r.max_flow_racer.account.application.error.SamePasswordException;
import io.github.cellul4r.max_flow_racer.account.application.error.WrongCurrentPasswordException;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.LoginLifetime;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordProblem;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiExceptionHandler;

/** Web layer only: the use case and the login session are mocks. {@code PasswordApiIntegrationTest} does it for real. */
@WebMvcTest(PasswordController.class)
@Import({ApiExceptionHandler.class, AccountExceptionHandler.class})
class PasswordControllerTest {
    private static final Instant TEN = Instant.parse("2026-12-26T10:00:00Z");
    private static final Account ANN = new Account(990_002, Email.of("ann@school.com"),
            Instant.parse("2026-12-25T10:00:00Z"), false);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ChangePasswordUseCase changePassword;

    @MockitoBean
    private LoginSession session;

    @TestConfiguration
    static class Ten {
        @Bean
        Clock clock() {
            return Clock.fixed(TEN, ZoneOffset.UTC);
        }
    }

    @Test
    void theRightPasswordStartsANewLogin() throws Exception {
        when(changePassword.execute(990_002, "blue-river7", "green-lake8")).thenReturn(ANN);
        when(session.start(eq(990_002L), any(), any())).thenReturn(new LoginLifetime(TEN, false));

        change("blue-river7", "green-lake8")
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"email": "ann@school.com", "emailConfirmed": false, "hasPassword": true,
                         "loginEndsAt": "2026-12-26T18:00:00Z", "canExtend": true,
                         "serverTime": "2026-12-26T10:00:00Z"}
                        """, JsonCompareMode.STRICT));
    }

    /** Not 401, because the person is logged in: a page would send them to the login page. */
    @ParameterizedTest
    @MethodSource("refusals")
    void aRefusalIsShownUnderItsInputAndTheLoginGoesOn(RuntimeException refusal, String input, String sentence)
            throws Exception {
        when(changePassword.execute(990_002, "blue-river7", "green-lake8")).thenThrow(refusal);

        change("blue-river7", "green-lake8")
                .andExpect(status().isBadRequest())
                .andExpect(content().json("""
                        {"message": "%2$s", "errors": [{"field": "%1$s", "message": "%2$s"}]}
                        """.formatted(input, sentence), JsonCompareMode.STRICT));
        verifyNoInteractions(session);
    }

    @Test
    void whenTooManyPasswordsAreCheckedAtOnceTheyCanTryAgain() throws Exception {
        when(changePassword.execute(990_002, "blue-river7", "green-lake8"))
                .thenThrow(new PasswordHasherBusyException());

        change("blue-river7", "green-lake8").andExpect(status().isServiceUnavailable());
        verifyNoInteractions(session);
    }

    @Test
    void needsAllItsParts() {
        Clock clock = Clock.systemUTC();
        assertThrows(IllegalArgumentException.class, () -> new PasswordController(null, session, clock));
        assertThrows(IllegalArgumentException.class, () -> new PasswordController(changePassword, null, clock));
        assertThrows(IllegalArgumentException.class, () -> new PasswordController(changePassword, session, null));
    }

    static Stream<Arguments> refusals() {
        return Stream.of(
                Arguments.of(new WrongCurrentPasswordException(), "currentPassword",
                        "Your current password is wrong. Please try again."),
                Arguments.of(new SamePasswordException(), "newPassword",
                        "This is already your password. Choose a new one."),
                Arguments.of(new InvalidNewPasswordException(PasswordProblem.MISSING), "newPassword",
                        "Enter a password."));
    }

    private ResultActions change(String current, String next) throws Exception {
        return mvc.perform(post("/api/accounts/me/password").principal(() -> "990002")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\": \"%s\", \"newPassword\": \"%s\"}".formatted(current, next)));
    }
}
