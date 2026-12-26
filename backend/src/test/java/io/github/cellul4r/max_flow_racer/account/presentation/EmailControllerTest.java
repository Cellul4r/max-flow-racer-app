package io.github.cellul4r.max_flow_racer.account.presentation;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import io.github.cellul4r.max_flow_racer.account.application.ConfirmEmailUseCase;
import io.github.cellul4r.max_flow_racer.account.application.CorrectEmailUseCase;
import io.github.cellul4r.max_flow_racer.account.application.SendConfirmationUseCase;
import io.github.cellul4r.max_flow_racer.account.application.error.EmailAlreadyConfirmedException;
import io.github.cellul4r.max_flow_racer.account.application.error.EmailAlreadyUsedException;
import io.github.cellul4r.max_flow_racer.account.application.error.InvalidEmailException;
import io.github.cellul4r.max_flow_racer.account.application.error.LinkNotWorkingException;
import io.github.cellul4r.max_flow_racer.account.application.error.TooManyEmailsException;
import io.github.cellul4r.max_flow_racer.account.application.error.WrongCurrentPasswordException;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.EmailProblem;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiExceptionHandler;

/** Web layer only: the use cases are mocks. {@code EmailLinksApiIntegrationTest} does it for real. */
@WebMvcTest(EmailController.class)
@Import({ApiExceptionHandler.class, AccountExceptionHandler.class})
class EmailControllerTest {
    private static final Account ANN = new Account(990_002, Email.of("ann@right-school.com"),
            Instant.parse("2026-12-25T10:00:00Z"), false);

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private ConfirmEmailUseCase confirmEmail;
    @MockitoBean
    private SendConfirmationUseCase sendConfirmation;
    @MockitoBean
    private CorrectEmailUseCase correctEmail;

    @Test
    void confirmingAnswersNothing() throws Exception {
        confirm().andExpect(status().isNoContent()).andExpect(content().string(""));

        verify(confirmEmail).execute("the-secret");
    }

    @Test
    void aLinkThatNoLongerWorksAnswers410() throws Exception {
        doThrow(new LinkNotWorkingException()).when(confirmEmail).execute("the-secret");

        confirm().andExpect(status().isGone()).andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void whoeverIsLoggedInGetsANewLink() throws Exception {
        sendAgain().andExpect(status().isNoContent()).andExpect(content().string(""));

        verify(sendConfirmation).execute(990_002);
    }

    @Test
    void afterTooManyLinksItAnswers429() throws Exception {
        doThrow(new TooManyEmailsException()).when(sendConfirmation).execute(990_002);

        sendAgain().andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.errors").doesNotExist());
    }

    @Test
    void whenThereIsNothingToConfirmItAnswers409() throws Exception {
        doThrow(new EmailAlreadyConfirmedException()).when(sendConfirmation).execute(990_002);

        sendAgain().andExpect(status().isConflict())
                .andExpect(content().json("{\"message\": \"Your email is already confirmed.\"}",
                        JsonCompareMode.STRICT));
    }

    @Test
    void aCorrectedEmailIsAnswered() throws Exception {
        when(correctEmail.execute(990_002, "Ann@Right-School.com", "blue-river7")).thenReturn(ANN);

        correct().andExpect(status().isOk())
                .andExpect(content().json("{\"email\": \"ann@right-school.com\"}", JsonCompareMode.STRICT));
    }

    @ParameterizedTest
    @MethodSource("refusals")
    void aRefusalIsShownUnderItsInput(RuntimeException refusal, int status, String input) throws Exception {
        when(correctEmail.execute(990_002, "Ann@Right-School.com", "blue-river7")).thenThrow(refusal);

        correct().andExpect(status().is(status))
                .andExpect(jsonPath("$.message").value(refusal.getMessage()))
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value(input))
                .andExpect(jsonPath("$.errors[0].message").value(refusal.getMessage()));
    }

    static Stream<Arguments> refusals() {
        return Stream.of(
                Arguments.of(new InvalidEmailException(EmailProblem.INVALID), 400, "email"),
                Arguments.of(new EmailAlreadyUsedException(), 409, "email"),
                Arguments.of(new WrongCurrentPasswordException(), 400, "currentPassword"));
    }

    @Test
    void needsAllItsUseCases() {
        var confirm = mock(ConfirmEmailUseCase.class);
        var send = mock(SendConfirmationUseCase.class);
        var correct = mock(CorrectEmailUseCase.class);

        assertThrows(IllegalArgumentException.class, () -> new EmailController(null, send, correct));
        assertThrows(IllegalArgumentException.class, () -> new EmailController(confirm, null, correct));
        assertThrows(IllegalArgumentException.class, () -> new EmailController(confirm, send, null));
    }

    private ResultActions confirm() throws Exception {
        return mvc.perform(post("/api/confirm-email").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\": \"the-secret\"}"));
    }

    private ResultActions sendAgain() throws Exception {
        return mvc.perform(post("/api/accounts/me/confirmation-email").principal(() -> "990002"));
    }

    private ResultActions correct() throws Exception {
        return mvc.perform(put("/api/accounts/me/email").principal(() -> "990002")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"Ann@Right-School.com\", \"currentPassword\": \"blue-river7\"}"));
    }
}
