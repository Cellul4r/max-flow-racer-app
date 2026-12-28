package io.github.cellul4r.max_flow_racer.config.limits;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.web.filter.OncePerRequestFilter;

import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Makes someone wait who does something in {@link Limits} too often (SEC-4).
 * Nobody is locked out: after the wait it works again.
 *
 * <p>It takes a token from their bucket before anything happens, and
 * gives it back when the answer doesn't count, such as after a right game
 * PIN. Counting only afterwards would let everyone through who asks a
 * thousand times at the same moment.
 */
final class TooManyRequestsFilter extends OncePerRequestFilter {
    private final Limits limits;
    private final Counters counters;

    TooManyRequestsFilter(Limits limits, Counters counters) {
        this.limits = limits;
        this.counters = counters;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain next)
            throws ServletException, IOException {
        List<Token> taken = new ArrayList<>();
        for (Rule rule : limits.about(request)) {
            Optional<String> who = rule.countedFor().in(request);
            if (who.isEmpty()) {
                continue;
            }
            Bucket bucket = counters.bucket(rule.countedFor(), rule.action(), rule.limit(), who.get());
            ConsumptionProbe attempt = bucket.tryConsumeAndReturnRemaining(1);
            if (!attempt.isConsumed()) {
                taken.forEach(Token::giveBack);
                rule.tooOften().answer(response, Duration.ofNanos(attempt.getNanosToWaitForRefill()));
                return;
            }
            taken.add(new Token(rule, bucket));
        }
        next.doFilter(request, response);
        taken.stream().filter(token -> !token.rule().counts().test(response.getStatus())).forEach(Token::giveBack);
    }

    private record Token(Rule rule, Bucket from) {
        void giveBack() {
            from.addTokens(1);
        }
    }
}
