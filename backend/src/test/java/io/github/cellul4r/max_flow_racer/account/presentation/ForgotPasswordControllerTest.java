package io.github.cellul4r.max_flow_racer.account.presentation;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import io.github.cellul4r.max_flow_racer.account.application.ChooseNewPasswordUseCase;
import io.github.cellul4r.max_flow_racer.account.application.RequestNewPasswordUseCase;
import io.github.cellul4r.max_flow_racer.account.application.error.InvalidEmailException;
import io.github.cellul4r.max_flow_racer.account.application.error.InvalidNewPasswordException;
import io.github.cellul4r.max_flow_racer.account.application.error.LinkNotWorkingException;
import io.github.cellul4r.max_flow_racer.account.application.error.PasswordHasherBusyException;
import io.github.cellul4r.max_flow_racer.account.domain.EmailProblem;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordProblem;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiExceptionHandler;

/** Web layer only: the use cases are mocks. {@code EmailLinksApiIntegrationTest} does it for real. */
@WebMvcTest(ForgotPasswordController.class)
@Import({ApiExceptionHandler.class, AccountExceptionHandler.class})
class ForgotPasswordControllerTest {
    private static final String CHOICE = "{\"token\": \"the-secret\", \"newPassword\": \"green-lake8\"}";

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private RequestNewPasswordUseCase requestNewPassword;
    @MockitoBean
    private ChooseNewPasswordUseCase chooseNewPassword;

    @Test
    void askingForALinkAnswersNothing() throws Exception {
        send("/api/forgot-password", "{\"email\": \"ann@school.com\"}")
                .andExpect(status().isNoContent()).andExpect(content().string(""));

        verify(requestNewPassword).execute("ann@school.com");
    }

    @Test
    void somethingThatIsNoEmailIsNamedUnderTheInput() throws Exception {
        doThrow(new InvalidEmailException(EmailProblem.INVALID)).when(requestNewPassword).execute("ann");

        send("/api/forgot-password", "{\"email\": \"ann\"}")
                .andExpect(status().isBadRequest())
                .andExpect(content().json("""
                        {"message": "%1$s", "errors": [{"field": "email", "message": "%1$s"}]}
                        """.formatted(EmailProblem.INVALID.message()), JsonCompareMode.STRICT));
    }

    /** Nobody is logged in by it: the person logs in with the new password. */
    @Test
    void choosingANewPasswordAnswersNothing() throws Exception {
        send("/api/new-password", CHOICE)
                .andExpect(status().isNoContent()).andExpect(content().string(""));

        verify(chooseNewPassword).execute("the-secret", "green-lake8");
    }

    /** A status of its own, so the page can offer a new link instead of marking the password. */
    @Test
    void aLinkThatNoLongerWorksAnswers410UnderNoInput() throws Exception {
        doThrow(new LinkNotWorkingException()).when(chooseNewPassword).execute("the-secret", "green-lake8");

        send("/api/new-password", CHOICE)
                .andExpect(status().isGone())
                .andExpect(content().json("{\"message\": \"This link doesn't work any more. "
                        + "Please ask for a new one.\"}", JsonCompareMode.STRICT));
    }

    @Test
    void aPasswordThatBreaksARuleIsNamedUnderTheInput() throws Exception {
        doThrow(new InvalidNewPasswordException(PasswordProblem.TOO_WEAK)).when(chooseNewPassword)
                .execute("the-secret", "green-lake8");

        send("/api/new-password", CHOICE)
                .andExpect(status().isBadRequest())
                .andExpect(content().json("""
                        {"message": "%1$s", "errors": [{"field": "newPassword", "message": "%1$s"}]}
                        """.formatted(PasswordProblem.TOO_WEAK.message()), JsonCompareMode.STRICT));
    }

    @Test
    void tooManyPeopleAtOnceCanTryAgain() throws Exception {
        doThrow(new PasswordHasherBusyException()).when(chooseNewPassword).execute("the-secret", "green-lake8");

        send("/api/new-password", CHOICE).andExpect(status().isServiceUnavailable());
    }

    @Test
    void needsBothUseCases() {
        var request = mock(RequestNewPasswordUseCase.class);
        var choose = mock(ChooseNewPasswordUseCase.class);

        assertThrows(IllegalArgumentException.class, () -> new ForgotPasswordController(null, choose));
        assertThrows(IllegalArgumentException.class, () -> new ForgotPasswordController(request, null));
    }

    private ResultActions send(String url, String body) throws Exception {
        return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
