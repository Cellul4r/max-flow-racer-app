package io.github.cellul4r.max_flow_racer.account.presentation;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import io.github.cellul4r.max_flow_racer.account.application.GetAccountUseCase;
import io.github.cellul4r.max_flow_racer.account.application.RegisterAccountUseCase;
import io.github.cellul4r.max_flow_racer.account.application.error.EmailAlreadyUsedException;
import io.github.cellul4r.max_flow_racer.account.application.error.InvalidRegistrationException;
import io.github.cellul4r.max_flow_racer.account.application.error.NotLoggedInException;
import io.github.cellul4r.max_flow_racer.account.application.error.PasswordHasherBusyException;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.EmailProblem;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordProblem;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiExceptionHandler;

/** Web layer only: the use cases are mocks, so no database, hashing or rules run here. */
@WebMvcTest(AccountController.class)
@Import({ApiExceptionHandler.class, AccountExceptionHandler.class})
class AccountControllerTest {
    private static final Account ANN = new Account(990_002, Email.of("ann@school.com"),
            Instant.parse("2026-12-25T10:00:00Z"));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RegisterAccountUseCase register;

    @MockitoBean
    private GetAccountUseCase getAccount;

    @Test
    void aNewAccountAnswers201WithOnlyItsEmail() throws Exception {
        when(register.execute("Ann@School.com", "blue-river7")).thenReturn(ANN);

        postAccount("{\"email\": \"Ann@School.com\", \"password\": \"blue-river7\"}")
                .andExpect(status().isCreated())
                .andExpect(content().json("{\"email\": \"ann@school.com\"}", JsonCompareMode.STRICT));
    }

    @Test
    void everyWrongFieldAnswers400WithItsOwnSentence() throws Exception {
        when(register.execute("ann", "short")).thenThrow(new InvalidRegistrationException(
                Optional.of(EmailProblem.INVALID), Optional.of(PasswordProblem.TOO_WEAK)));

        postAccount("{\"email\": \"ann\", \"password\": \"short\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length()").value(2))
                .andExpect(jsonPath("$.errors[0].field").value("email"))
                .andExpect(jsonPath("$.errors[0].message").value(EmailProblem.INVALID.message()))
                .andExpect(jsonPath("$.errors[1].field").value("password"))
                .andExpect(jsonPath("$.errors[1].message").value(PasswordProblem.TOO_WEAK.message()));
    }

    /** A missing field reaches the use case as null, so the person gets its sentence, not "must not be null". */
    @Test
    void aMissingPasswordAnswers400UnderThePasswordOnly() throws Exception {
        when(register.execute("ann@school.com", null)).thenThrow(new InvalidRegistrationException(
                Optional.empty(), Optional.of(PasswordProblem.MISSING)));

        postAccount("{\"email\": \"ann@school.com\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value("password"))
                .andExpect(jsonPath("$.errors[0].message").value(PasswordProblem.MISSING.message()));
    }

    @Test
    void aTakenEmailAnswers409UnderTheEmail() throws Exception {
        when(register.execute("ann@school.com", "blue-river7")).thenThrow(new EmailAlreadyUsedException());

        postAccount("{\"email\": \"ann@school.com\", \"password\": \"blue-river7\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value("email"));
    }

    @Test
    void tooManyPeopleAtOnceAnswers503UnderNoField() throws Exception {
        when(register.execute("ann@school.com", "blue-river7")).thenThrow(new PasswordHasherBusyException());

        postAccount("{\"email\": \"ann@school.com\", \"password\": \"blue-river7\"}")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.errors").doesNotExist());
    }

    @Test
    void whoeverIsLoggedInGetsTheirEmail() throws Exception {
        when(getAccount.execute(990_002)).thenReturn(ANN);

        mvc.perform(get("/api/accounts/me").principal(() -> "990002"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"email\": \"ann@school.com\"}", JsonCompareMode.STRICT));
    }

    @Test
    void aLoginWithoutAnAccountAnswers401() throws Exception {
        when(getAccount.execute(990_003)).thenThrow(new NotLoggedInException());

        mvc.perform(get("/api/accounts/me").principal(() -> "990003"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().json("{\"message\": \"Please log in first.\"}", JsonCompareMode.STRICT));
    }

    @Test
    void needsItsUseCases() {
        assertThrows(IllegalArgumentException.class, () -> new AccountController(null, getAccount));
        assertThrows(IllegalArgumentException.class, () -> new AccountController(register, null));
    }

    private ResultActions postAccount(String body) throws Exception {
        return mvc.perform(post("/api/accounts").contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
