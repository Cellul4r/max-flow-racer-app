package io.github.cellul4r.max_flow_racer.config.limits;

import java.time.Duration;
import java.util.List;

import org.springframework.http.HttpMethod;

import io.github.cellul4r.max_flow_racer.account.presentation.GoogleLoginStart;
import io.github.cellul4r.max_flow_racer.config.limits.Rule.Url;
import io.github.cellul4r.max_flow_racer.livesession.presentation.live.LiveConnectionLimits;
import io.github.cellul4r.max_flow_racer.shared.limits.Limit;
import jakarta.servlet.http.HttpServletRequest;
import tools.jackson.databind.json.JsonMapper;

/**
 * The table of everything that can be done only so often (SEC-4). A new URL
 * that costs much, or that somebody could use to guess or to spam, gets a row
 * here.
 *
 * <p>A whole school is one address, so what players do there before they have
 * a seat follows from how many of them may sit behind it. What a teacher, or
 * one player in a game does, has numbers of its own.
 */
final class Limits {
    private static final Duration SECOND = Duration.ofSeconds(1);
    private static final Duration MINUTE = Duration.ofMinutes(1);
    private static final Duration HOUR = Duration.ofHours(1);
    private static final int SWITCHING_PROTOCOLS = 101;
    private static final int OK = 200;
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
                new Rule("wrong game PIN", CountedFor.ADDRESS,
                        List.of(Url.read("/api/join-codes/{joinCode}"), post("/api/seats")),
                        new Limit(playersPerAddress, 10, MINUTE), status -> status == NOT_FOUND,
                        TooOften.sentence(json, "Too many wrong game PINs were tried here.", "joinCode")),
                // Every player can join twice at the same moment.
                new Rule("new seat", CountedFor.ADDRESS, List.of(post("/api/seats")),
                        new Limit(2 * playersPerAddress, playersPerAddress, MINUTE), status -> status == CREATED,
                        TooOften.sentence(json, "Many players are joining right now.", "nickname")),
                // Each means an email, and an account also a slow password hash. A taken email counts too, or
                // somebody could ask for a whole list of people who has an account.
                new Rule("account or email link", CountedFor.ADDRESS,
                        List.of(post("/api/accounts"), post("/api/forgot-password")),
                        new Limit(30, 30, HOUR), status -> status < BAD_REQUEST || status == CONFLICT,
                        TooOften.sentence(json, "You did this very often.")),
                // Each saves a row for 10 minutes, so that the browser is known when it comes back.
                new Rule("trip to Google", CountedFor.ADDRESS, List.of(Url.of(HttpMethod.GET, GoogleLoginStart.PATH)),
                        new Limit(30, 2, MINUTE), status -> status == FOUND,
                        TooOften.page(site + "/login?google=try-later")),
                // Every player can ask twice at the same moment, in the playground, which needs no login.
                new Rule("new network", CountedFor.ADDRESS, List.of(post("/api/problem-previews")),
                        new Limit(2 * playersPerAddress, playersPerAddress, MINUTE), status -> status == OK,
                        TooOften.sentence(json, "You did this very often.")),
                // Every player can come back from a broken Wi-Fi 4 times at the same moment. Only a connection that
                // really opened counts, or another website could use up the number of a whole school.
                new Rule("live connection", CountedFor.ADDRESS, List.of(Url.of(HttpMethod.GET, "/api/live")),
                        new Limit(LiveConnectionLimits.FOR_EACH_PLAYER * playersPerAddress,
                                LiveConnectionLimits.FOR_EACH_PLAYER * playersPerAddress, MINUTE),
                        status -> status == SWITCHING_PROTOCOLS,
                        TooOften.sentence(json, "Many pages are connecting right now.")),
                // Faster than anyone plays by hand. A refused move costs as much work as a right one, and a new
                // avatar is sent to the whole lobby.
                new Rule("playing", CountedFor.PLAYER,
                        List.of(attempt("moves"), attempt("undo"), attempt("redo"), attempt("move-to-step"),
                                attempt("restart"), attempt("final-answer"), put("/api/seats/me/avatar")),
                        new Limit(60, 3, SECOND), everyStatus -> true,
                        TooOften.sentence(json, "You're going too fast.")),
                // Each stays in the database.
                new Rule("launched game", CountedFor.HOST, List.of(post("/api/sessions")),
                        new Limit(30, 30, HOUR), status -> status == CREATED,
                        TooOften.sentence(json, "You did this very often.")),
                new Rule("saved game", CountedFor.HOST,
                        List.of(post("/api/game-configurations"), put("/api/game-configurations/{id}")),
                        new Limit(60, 60, HOUR), status -> status < BAD_REQUEST,
                        TooOften.sentence(json, "You did this very often.")));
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

    private static Url put(String path) {
        return Url.of(HttpMethod.PUT, path);
    }

    private static Url attempt(String action) {
        return post("/api/seats/me/rounds/{roundNumber}/attempt/" + action);
    }
}
