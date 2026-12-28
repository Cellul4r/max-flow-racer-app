package io.github.cellul4r.max_flow_racer.support;

import static io.github.cellul4r.max_flow_racer.support.LoggedIn.loggedInAs;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import jakarta.servlet.http.Cookie;

/**
 * The HTTP steps of a game for the live-update tests (LS-6): a host launches,
 * players join, the host starts and ends rounds. Each game gets a host of its
 * own, so test classes never see each other's games.
 */
public final class LiveGameSteps {
    private static final String SEAT_COOKIE = "mfr_seat";

    private final MockMvc mvc;
    private final JdbcTemplate jdbc;

    public LiveGameSteps(MockMvc mvc, JdbcTemplate jdbc) {
        this.mvc = mvc;
        this.jdbc = jdbc;
    }

    public record Game(long host, String hostCookie, long id, String pin) {
        public Game(long host, long id, String pin) {
            this(host, null, id, pin);
        }
    }

    public record Seat(long playerId, String cookie) {
    }

    /** A Guided game of {@code rounds} 5-minute rounds, launched by a newly registered, logged-in host. */
    public Game launch(int rounds) throws Exception {
        return launchWithNewHost(rounds, "GUIDED");
    }

    /** The same game, launched by a host the test knows. */
    public Game launchBy(long host, int rounds) throws Exception {
        return launch(host, null, rounds, "GUIDED");
    }

    /** A Challenge game, which saves a move's numbers even when they are wrong. */
    public Game launchChallenge(int rounds) throws Exception {
        return launchWithNewHost(rounds, "CHALLENGE");
    }

    private Game launchWithNewHost(int rounds, String mode) throws Exception {
        String email = "host-" + UUID.randomUUID() + "@school.com";
        long hostId = TestAccounts.newHostWithPassword(jdbc, email);
        var browser = new Browser(mvc);
        browser.logIn(email, "blue-river7");
        return launch(hostId, browser.loginCookie(), rounds, mode);
    }

    private Game launch(long host, String hostCookie, int rounds, String mode) throws Exception {
        String roundsJson = IntStream.rangeClosed(1, rounds)
                .mapToObj(n -> """
                        { "roundNumber": %d, "timeLimitMinutes": 5, "problem":
                          { "type": "PREVIEW", "requestedSeed": "%d", "generatorVersion": "dag-v1" } }"""
                        .formatted(n, 30 + n))
                .collect(Collectors.joining(", "));
        MvcResult configuration = mvc.perform(post("/api/game-configurations").with(loggedInAs(host))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "Live race", "description": null, "difficulty": "EASY",
                                  "mode": "%s", "penaltiesEnabled": false, "spectatingEnabled": false,
                                  "rounds": [ %s ] }
                                """.formatted(mode, roundsJson)))
                .andExpect(status().isCreated())
                .andReturn();
        MvcResult session = mvc.perform(post("/api/sessions").with(loggedInAs(host))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"configurationId\": %d }".formatted(longAt(configuration, "$.id"))))
                .andExpect(status().isCreated())
                .andReturn();
        return new Game(host, hostCookie, longAt(session, "$.id"), JsonPath.read(body(session), "$.joinCode"));
    }

    public Seat join(Game game, String nickname) throws Exception {
        return join(game, nickname, post("/api/seats"));
    }

    /** Joins from the browser that holds the earlier seat, which sends that seat's cookie along. */
    public Seat joinFromTheSameBrowser(Game game, String nickname, Seat earlier) throws Exception {
        return join(game, nickname, post("/api/seats").cookie(new Cookie(SEAT_COOKIE, earlier.cookie())));
    }

    private Seat join(Game game, String nickname, MockHttpServletRequestBuilder request) throws Exception {
        MvcResult joined = mvc.perform(request.contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinCode\": \"%s\", \"nickname\": \"%s\"}".formatted(game.pin(), nickname)))
                .andExpect(status().isCreated())
                .andReturn();
        String header = joined.getResponse().getHeader("Set-Cookie");
        String cookie = header.substring((SEAT_COOKIE + "=").length(), header.indexOf(';'));
        return new Seat(longAt(joined, "$.playerId"), cookie);
    }

    public ResultActions changeAvatar(Seat seat, String avatar) throws Exception {
        return mvc.perform(put("/api/seats/me/avatar").cookie(new Cookie(SEAT_COOKIE, seat.cookie()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"avatar\": \"%s\"}".formatted(avatar)));
    }

    public ResultActions remove(Game game, Seat seat) throws Exception {
        return mvc.perform(delete("/api/sessions/%d/players/%d".formatted(game.id(), seat.playerId()))
                .with(loggedInAs(game.host())));
    }

    /** The player leaves the lobby by themselves (LS-9). */
    public ResultActions leave(Seat seat) throws Exception {
        return mvc.perform(delete("/api/seats/me").cookie(new Cookie(SEAT_COOKIE, seat.cookie())));
    }

    public ResultActions startRound(Game game, int roundNumber) throws Exception {
        return mvc.perform(post("/api/sessions/%d/rounds/%d/start".formatted(game.id(), roundNumber))
                .with(loggedInAs(game.host())));
    }

    public ResultActions skipCountdown(Game game, int roundNumber) throws Exception {
        return mvc.perform(post("/api/sessions/%d/rounds/%d/skip-countdown".formatted(game.id(), roundNumber))
                .with(loggedInAs(game.host())));
    }

    public ResultActions endRound(Game game, int roundNumber) throws Exception {
        return mvc.perform(post("/api/sessions/%d/rounds/%d/end".formatted(game.id(), roundNumber))
                .with(loggedInAs(game.host())));
    }

    public ResultActions endGame(Game game) throws Exception {
        return mvc.perform(post("/api/sessions/%d/end".formatted(game.id())).with(loggedInAs(game.host())));
    }

    /** As if the round had started 6 minutes ago, so its 5 minutes are up. */
    public void moveRoundIntoThePast(Game game, int roundNumber) {
        jdbc.update("""
                UPDATE session_rounds
                SET countdown_started_at = countdown_started_at - INTERVAL '6 minutes',
                    started_at = started_at - INTERVAL '6 minutes',
                    deadline_at = deadline_at - INTERVAL '6 minutes'
                WHERE session_id = ? AND round_number = ?
                """, game.id(), roundNumber);
    }

    /** As if the host had started the round 6 seconds ago: the countdown is over and the round is open. */
    public void skipTheCountdown(Game game, int roundNumber) {
        jdbc.update("""
                UPDATE session_rounds
                SET countdown_started_at = countdown_started_at - INTERVAL '6 seconds',
                    started_at = started_at - INTERVAL '6 seconds',
                    deadline_at = deadline_at - INTERVAL '6 seconds'
                WHERE session_id = ? AND round_number = ?
                """, game.id(), roundNumber);
    }

    /** The host's player list, with whether each player is connected (LS-6e). */
    public ResultActions players(Game game) throws Exception {
        return mvc.perform(get("/api/sessions/%d/players".formatted(game.id())).with(loggedInAs(game.host())));
    }

    /** The game as its host reads it. */
    public ResultActions hostView(Game game) throws Exception {
        return mvc.perform(get("/api/sessions/%d".formatted(game.id())).with(loggedInAs(game.host())));
    }

    /** The game as this player reads it. */
    public ResultActions playerView(Seat seat) throws Exception {
        return mvc.perform(get("/api/seats/me").cookie(new Cookie(SEAT_COOKIE, seat.cookie())));
    }

    public ResultActions scoreboard(Game game, int roundNumber) throws Exception {
        return mvc.perform(get("/api/sessions/%d/rounds/%d/scoreboard".formatted(game.id(), roundNumber))
                .with(loggedInAs(game.host())));
    }

    /** The host's view of the game's results: its ended rounds and standings (LS-4g). */
    public ResultActions results(Game game) throws Exception {
        return mvc.perform(get("/api/sessions/%d/results".formatted(game.id())).with(loggedInAs(game.host())));
    }

    /**
     * As if the game had been launched 10 minutes ago, before a round moved
     * {@link #moveRoundIntoThePast into the past}: a game that ends at that
     * round's deadline must still end after its launch.
     */
    public void moveLaunchIntoThePast(Game game) {
        jdbc.update("UPDATE game_sessions SET launched_at = launched_at - INTERVAL '10 minutes' WHERE id = ?",
                game.id());
    }

    /** As if the whole finished game had happened this much earlier. Its own times move together. */
    public void moveFinishedGameIntoThePast(Game game, int minutes) {
        jdbc.update("""
                UPDATE game_sessions
                SET launched_at = launched_at - make_interval(mins => ?),
                    host_disconnected_at = host_disconnected_at - make_interval(mins => ?),
                    ended_at = ended_at - make_interval(mins => ?)
                WHERE id = ?
                """, minutes, minutes, minutes, game.id());
    }

    public static String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString();
    }

    private static long longAt(MvcResult result, String path) throws Exception {
        Number value = JsonPath.read(body(result), path);
        return value.longValue();
    }
}
