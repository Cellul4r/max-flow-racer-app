package io.github.cellul4r.max_flow_racer.config.limits;

import java.time.Duration;
import java.util.List;

import org.springframework.http.HttpMethod;

import io.github.cellul4r.max_flow_racer.account.presentation.GoogleLoginStart;
import io.github.cellul4r.max_flow_racer.config.limits.Rule.Url;
import io.github.cellul4r.max_flow_racer.shared.limits.Limit;
import jakarta.servlet.http.HttpServletRequest;
import tools.jackson.databind.json.JsonMapper;

/**
 * The table of everything that one visitor can do only so often (SEC-4). A
 * new URL that costs much, or that somebody could use to guess or to spam,
 * gets a row here.
 *
 * <p>A whole school is one visitor, so the numbers follow from how many
 * players may sit behind one address. What only a teacher does has numbers
 * of its own.
 */
final class Limits {
    private static final Duration MINUTE = Duration.ofMinutes(1);
    private static final Duration HOUR = Duration.ofHours(1);
    private static final int CREATED = 201;
    private static final int FOUND = 302;
    private static final int BAD_REQUEST = 400;
    private static final int NOT_FOUND = 404;
    private static final int CONFLICT = 409;

    private final List<Rule> rules;

    /** {@code site} is the address of our site, from the settings and never from the request. */
    Limits(int playersPerAddress, String site, JsonMapper json) {
        rules = List.of(
                // Every player may mistype once at the same moment. After that a guesser needs about 69 days
                // to find one open game among the million PINs.
                new Rule("wrong game PIN", List.of(Url.read("/api/join-codes/{joinCode}"), post("/api/seats")),
                        new Limit(playersPerAddress, 10, MINUTE), status -> status == NOT_FOUND,
                        TooOften.sentence(json, "Too many wrong game PINs were tried here.", "joinCode")),
                // Every player can join twice at the same moment.
                new Rule("new seat", List.of(post("/api/seats")),
                        new Limit(2 * playersPerAddress, playersPerAddress, MINUTE), status -> status == CREATED,
                        TooOften.sentence(json, "Many players are joining right now.", "nickname")),
                // Each means an email, and an account also a slow password hash. A taken email counts too, or
                // somebody could ask for a whole list of people who has an account.
                new Rule("account or email link", List.of(post("/api/accounts"), post("/api/forgot-password")),
                        new Limit(30, 30, HOUR), status -> status < BAD_REQUEST || status == CONFLICT,
                        TooOften.sentence(json, "You did this very often.")),
                // Each saves a row for 10 minutes, so that the browser is known when it comes back.
                new Rule("trip to Google", List.of(Url.of(HttpMethod.GET, GoogleLoginStart.PATH)),
                        new Limit(30, 2, MINUTE), status -> status == FOUND,
                        TooOften.page(site + "/login?google=try-later")));
    }

    List<Rule> all() {
        return rules;
    }

    List<Rule> about(HttpServletRequest request) {
        return rules.stream().filter(rule -> rule.isAbout(request)).toList();
    }

    private static Url post(String path) {
        return Url.of(HttpMethod.POST, path);
    }
}
