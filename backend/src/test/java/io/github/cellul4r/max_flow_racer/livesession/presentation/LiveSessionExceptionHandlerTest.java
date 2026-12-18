package io.github.cellul4r.max_flow_racer.livesession.presentation;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.cellul4r.max_flow_racer.livesession.application.error.ConflictException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.InvalidInputException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.LiveSessionException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.NotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.SeatRequiredException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.UnavailableException;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiExceptionHandler;

/**
 * The sign board: each error category gets one status, and the error's own
 * sentence goes to the frontend, under its input when it names one. Every
 * live-session error is thrown here from a stand-in controller in the
 * presentation package, which also proves the handler covers the whole
 * package, not a list of controllers.
 */
class LiveSessionExceptionHandlerTest {

    /** The one decision this handler makes. */
    private static final Map<Class<? extends LiveSessionException>, Integer> STATUS = Map.of(
            InvalidInputException.class, 400,
            SeatRequiredException.class, 401,
            NotFoundException.class, 404,
            ConflictException.class, 409,
            UnavailableException.class, 503);

    private final ThrowingController controller = new ThrowingController();
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new LiveSessionExceptionHandler(), new ApiExceptionHandler())
            .build();

    @ParameterizedTest(name = "{2}")
    @MethodSource("io.github.cellul4r.max_flow_racer.livesession.application.error.LiveSessionExceptionsTest#everyError")
    void answersWithItsCategorysStatusAndTheErrorsOwnSentence(LiveSessionException error,
            Class<? extends LiveSessionException> category, String sentence, String field) throws Exception {
        ResultActions result = failWith(error)
                .andExpect(status().is(STATUS.get(category)))
                .andExpect(jsonPath("$.message").value(sentence));

        if (field == null) {
            result.andExpect(jsonPath("$.errors").doesNotExist());
        } else {
            result.andExpect(jsonPath("$.errors.length()").value(1))
                    .andExpect(jsonPath("$.errors[0].field").value(field))
                    .andExpect(jsonPath("$.errors[0].message").value(sentence));
        }
    }

    @Test
    void anyOtherFailureStillGetsTheSharedGeneric500() throws Exception {
        failWith(new IllegalStateException("database details"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("An unexpected server error occurred."));
    }

    private ResultActions failWith(RuntimeException error) throws Exception {
        controller.next = error;
        return mvc.perform(get("/test/fail"));
    }

    /**
     * Nested in a test class, so Spring Boot's test type filter keeps it out of
     * every full application context; only this standalone setup uses it.
     */
    @RestController
    static final class ThrowingController {
        private RuntimeException next;

        @GetMapping("/test/fail")
        String fail() {
            throw next;
        }
    }
}
