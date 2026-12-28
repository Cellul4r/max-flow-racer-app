package io.github.cellul4r.max_flow_racer.config.limits;

import java.io.IOException;
import java.time.Duration;
import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiErrorResponse;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.FieldViolation;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

/** The answer to someone who is over a limit. */
@FunctionalInterface
interface TooOften {
    void answer(HttpServletResponse response, Duration wait) throws IOException;

    /**
     * 429, which says how long to wait: "{@code what} Please try again in 6
     * seconds." A page shows it under these inputs, if there are any.
     */
    static TooOften sentence(JsonMapper json, String what, String... inputs) {
        return (response, wait) -> {
            String sentence = what + " Please try again in " + inWords(wait) + ".";
            List<FieldViolation> under = List.of(inputs).stream()
                    .map(input -> new FieldViolation(input, sentence)).toList();
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(seconds(wait)));
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            json.writeValue(response.getOutputStream(), new ApiErrorResponse(sentence, under));
        };
    }

    /** For a link that the browser opens itself, where a person would only see JSON: the page that explains it. */
    static TooOften page(String address) {
        return (response, wait) -> response.sendRedirect(address);
    }

    private static String inWords(Duration wait) {
        long seconds = seconds(wait);
        return seconds < 60 ? count(seconds, "second") : count(Math.ceilDiv(seconds, 60), "minute");
    }

    /** Rounded up, or the next try would come a moment too early. */
    private static long seconds(Duration wait) {
        return Math.max(1, Math.ceilDiv(wait.toMillis(), 1_000));
    }

    private static String count(long number, String unit) {
        return number + " " + unit + (number == 1 ? "" : "s");
    }
}
