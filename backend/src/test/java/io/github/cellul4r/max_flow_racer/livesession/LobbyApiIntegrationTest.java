package io.github.cellul4r.max_flow_racer.livesession;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import io.github.cellul4r.max_flow_racer.livesession.application.round.CloseDueRoundsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Lobby;
import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;
import jakarta.servlet.http.Cookie;

/**
 * Joining the lobby for real: HTTP, use cases, the JPA adapter and Postgres.
 * Each test launches its own game through the API, as a host would. Cookies
 * are carried by hand, as a browser would. The host starts and ends rounds
 * through the API. The deadline job is switched off here, so a test runs one
 * tick itself after moving a round's times into the past with SQL. Attempts
 * are inserted with SQL, so their finish times, and the points scored from
 * them, are exact; {@code GameplayApiIntegrationTest} plays them over HTTP.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LobbyApiIntegrationTest extends PostgresContainerTest {

    private static final String OWNER_HEADER = "X-Owner-Id";
    private static final String SEAT_COOKIE = "mfr_seat";
    private static final AtomicLong HOSTS = new AtomicLong(950_000);
    /** Everything a player reads with their seat cookie. */
    private static final List<String> SEAT_PATHS = List.of("/api/seats/me", "/api/seats/me/results",
            "/api/seats/me/rounds/1/results", "/api/seats/me/rounds/1/attempt");
    private static final SecureRandom RANDOM = new SecureRandom();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private CloseDueRoundsUseCase closeDueRounds;

    @Test
    void aPlayerChecksThePinJoinsAndGetsTheSameSeatBackFromTheSameBrowser() throws Exception {
        Game game = launchGame();

        mvc.perform(get("/api/join-codes/" + game.pin())).andExpect(status().isNoContent());
        MvcResult joined = join(game.pin(), "  Alex  ")
                .andExpect(status().isCreated())
                .andExpect(header().string("Set-Cookie", containsString("HttpOnly")))
                .andExpect(jsonPath("$.sessionId").value(game.sessionId()))
                .andExpect(jsonPath("$.nickname").value("Alex"))
                .andReturn();
        Cookie alex = seatCookie(joined);
        long alexId = longAt(joined, "$.playerId");

        join(game.pin(), "Alex again", alex)
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Set-Cookie"))
                .andExpect(jsonPath("$.playerId").value(alexId))
                .andExpect(jsonPath("$.nickname").value("Alex"));
        join(game.pin(), "aLEX")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors[0].field").value("nickname"))
                .andExpect(jsonPath("$.message")
                        .value("Someone in this game already has that nickname. Try another one."));
        assertEquals(1, activePlayers(game));
    }

    @Test
    void theLobbyShowsEveryoneAndAnAvatarChangeReachesTheHostsList() throws Exception {
        Game game = launchGame();
        Cookie alex = seatCookie(join(game.pin(), "Alex").andReturn());
        join(game.pin(), "Bo").andExpect(status().isCreated());

        String lobby = mvc.perform(get("/api/seats/me").cookie(alex))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Friday race"))
                .andExpect(jsonPath("$.state").value("LOBBY"))
                .andExpect(jsonPath("$.me.nickname").value("Alex"))
                .andExpect(jsonPath("$.players[*].nickname").value(contains("Alex", "Bo")))
                .andReturn().getResponse().getContentAsString();
        assertThat(lobby, not(containsString(alex.getValue())));

        mvc.perform(put("/api/seats/me/avatar").cookie(alex).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"avatar\": \"HEXAGON\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatar").value("HEXAGON"));
        hostList(game)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nickname").value("Alex"))
                .andExpect(jsonPath("$[0].avatar").value("HEXAGON"))
                .andExpect(jsonPath("$[1].nickname").value("Bo"));
    }

    @Test
    void aRemovedPlayersCookieStopsWorkingAndTheyMayJoinAgainAsNew() throws Exception {
        Game game = launchGame();
        MvcResult joined = join(game.pin(), "Alex").andReturn();
        Cookie alex = seatCookie(joined);
        long alexId = longAt(joined, "$.playerId");

        mvc.perform(delete("/api/sessions/%d/players/%d".formatted(game.sessionId(), alexId))
                        .header(OWNER_HEADER, game.host()))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/seats/me").cookie(alex))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("You're not in this game. Enter the game PIN to join."));
        MvcResult again = join(game.pin(), "Alex", alex).andExpect(status().isCreated()).andReturn();
        assertNotEquals(alexId, longAt(again, "$.playerId"));
        assertNotEquals(alex.getValue(), seatCookie(again).getValue());
        mvc.perform(delete("/api/sessions/%d/players/%d".formatted(game.sessionId(), alexId))
                        .header(OWNER_HEADER, game.host()))
                .andExpect(status().isNotFound());
    }

    @Test
    void joiningAnotherGameFreesThePlayersPlaceInTheOldLobby() throws Exception {
        Game oldGame = launchGame();
        Game newGame = launchGame();
        Cookie old = seatCookie(join(oldGame.pin(), "Alex").andReturn());

        Cookie current = seatCookie(join(newGame.pin(), "Alex", old).andExpect(status().isCreated()).andReturn());

        hostList(oldGame).andExpect(status().isOk()).andExpect(jsonPath("$").value(hasSize(0)));
        mvc.perform(get("/api/seats/me").cookie(current))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessionId").value(newGame.sessionId()));
        join(oldGame.pin(), "Alex").andExpect(status().isCreated());
    }

    @Test
    void anotherHostCanNeitherSeeNorRemoveTheGamesPlayers() throws Exception {
        Game game = launchGame();
        long alexId = longAt(join(game.pin(), "Alex").andReturn(), "$.playerId");
        long stranger = HOSTS.incrementAndGet();

        mvc.perform(get("/api/sessions/%d/players".formatted(game.sessionId())).header(OWNER_HEADER, stranger))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/sessions/%d/players/%d".formatted(game.sessionId(), alexId))
                        .header(OWNER_HEADER, stranger))
                .andExpect(status().isNotFound());
        assertEquals(1, activePlayers(game));
    }

    @Test
    void theHostStartsTheFirstRoundOnceSomeoneHasJoined() throws Exception {
        Game game = launchGame();
        startRound(game, 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Wait for at least one player to join."));
        Cookie alex = seatCookie(join(game.pin(), "Alex").andReturn());

        MvcResult started = startRound(game, 1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("IN_ROUND"))
                .andExpect(jsonPath("$.rounds[0].state").value("COUNTDOWN"))
                .andExpect(jsonPath("$.serverTime").isString())
                .andReturn();

        String countdown = JsonPath.read(started.getResponse().getContentAsString(), "$.rounds[0].countdownStartedAt");
        String deadline = JsonPath.read(started.getResponse().getContentAsString(), "$.rounds[0].deadlineAt");
        mvc.perform(get("/api/seats/me").cookie(alex))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("IN_ROUND"))
                .andExpect(jsonPath("$.rounds[0].countdownStartedAt").value(countdown))
                .andExpect(jsonPath("$.rounds[0].deadlineAt").value(deadline))
                .andExpect(jsonPath("$.rounds[0].problemId").doesNotExist())
                .andExpect(jsonPath("$.serverTime").isString());
        mvc.perform(get("/api/sessions/" + game.sessionId()).header(OWNER_HEADER, game.host()))
                .andExpect(jsonPath("$.rounds[0].countdownStartedAt").value(countdown));
        startRound(game, 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A round is still running. End it before starting another one."));
        startRound(game, 2)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("This game has no round with that number."));
        mvc.perform(post("/api/sessions/%d/rounds/1/start".formatted(game.sessionId())).header(OWNER_HEADER,
                        game.host() + 1))
                .andExpect(status().isNotFound());
    }

    /**
     * A three-round game to the end: the host ends round 1, the deadline job
     * ends round 2, and ending round 3 finishes the game and frees its PIN.
     */
    @Test
    void roundsEndByTheHostOrTheDeadlineUntilTheGameFinishes() throws Exception {
        Game game = launchGame(3);
        Cookie alex = seatCookie(join(game.pin(), "Alex").andReturn());
        startRound(game, 1).andExpect(status().isOk());

        endRound(game, 1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("BETWEEN_ROUNDS"))
                .andExpect(jsonPath("$.rounds[0].state").value("ENDED"))
                .andExpect(jsonPath("$.rounds[0].endReason").value("HOST"))
                .andExpect(jsonPath("$.rounds[0].endedAt").isString())
                .andExpect(jsonPath("$.rounds[1].state").value("PENDING"));
        endRound(game, 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("That round has already ended."));
        endRound(game, 2)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("That round hasn't started yet."));
        mvc.perform(post("/api/sessions/%d/rounds/1/end".formatted(game.sessionId()))
                        .header(OWNER_HEADER, game.host() + 1))
                .andExpect(status().isNotFound());

        startRound(game, 2).andExpect(status().isOk());
        moveRoundIntoThePast(game, 2);
        closeDueRounds.execute();

        mvc.perform(get("/api/seats/me").cookie(alex))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("BETWEEN_ROUNDS"))
                .andExpect(jsonPath("$.rounds[1].state").value("ENDED"))
                .andExpect(jsonPath("$.rounds[1].endReason").value("TIME_UP"));

        startRound(game, 3).andExpect(status().isOk());
        endRound(game, 3)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("FINISHED"));
        startRound(game, 3)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This game has finished."));
        mvc.perform(get("/api/join-codes/" + game.pin())).andExpect(status().isNotFound());
        mvc.perform(get("/api/seats/me").cookie(alex))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("FINISHED"));
    }

    @Test
    void theHostAndEveryPlayerSeeEachRoundsResultsAndTheTotals() throws Exception {
        Game game = launchGame(2);
        MvcResult alexJoined = join(game.pin(), "Alex").andReturn();
        MvcResult boJoined = join(game.pin(), "Bo").andReturn();
        Cookie alex = seatCookie(alexJoined);
        Cookie bo = seatCookie(boJoined);
        long alexId = longAt(alexJoined, "$.playerId");
        long boId = longAt(boJoined, "$.playerId");

        gameResults(game)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("LOBBY"))
                .andExpect(jsonPath("$.endedRounds", hasSize(0)))
                .andExpect(jsonPath("$.standings[*].totalPoints", contains(0, 0)))
                .andExpect(jsonPath("$.standings[*].rank", contains(1, 1)));

        startRound(game, 1).andExpect(status().isOk());
        roundResults(game, 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This round's results show once it has ended."));
        // Alex finishes 60 s into the 5-minute round with one wrong final answer; Bo never acts.
        moveRoundIntoThePast(game, 1);
        insertAttempt(game, 1, alexId, "VERIFIED_FINISHED", 1, "started_at + INTERVAL '60 seconds'");
        closeDueRounds.execute();

        roundResults(game, 1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.endReason").value("TIME_UP"))
                .andExpect(jsonPath("$.myPlayerId").value(nullValue()))
                .andExpect(jsonPath("$.rows[0].playerId").value(alexId))
                .andExpect(jsonPath("$.rows[0].status").value("FINISHED"))
                .andExpect(jsonPath("$.rows[0].points").value(750))
                .andExpect(jsonPath("$.rows[0].timeTakenMillis").value(60_000))
                .andExpect(jsonPath("$.rows[0].wrongFinalAnswers").value(1))
                .andExpect(jsonPath("$.rows[1].playerId").value(boId))
                .andExpect(jsonPath("$.rows[1].nickname").value("Bo"))
                .andExpect(jsonPath("$.rows[1].status").value("TIMEOUT"))
                .andExpect(jsonPath("$.rows[1].points").value(0))
                .andExpect(jsonPath("$.rows[1].rank").value(2));
        mvc.perform(get("/api/seats/me/rounds/1/results").cookie(bo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myPlayerId").value(boId))
                .andExpect(jsonPath("$.rows[0].points").value(750));
        assertEquals(750, jdbc.queryForObject("SELECT completion_points FROM player_attempts WHERE participant_id = ?",
                Integer.class, alexId), "the results show the points stored when the round ended");

        // Bo gives two wrong final answers and is still solving when the host ends the last round.
        startRound(game, 2).andExpect(status().isOk());
        insertAttempt(game, 2, boId, "SOLVING", 2, "NULL");
        endRound(game, 2).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("FINISHED"));

        roundResults(game, 2)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.endReason").value("HOST"))
                .andExpect(jsonPath("$.rows[*].status", contains("ENDED_BY_HOST", "ENDED_BY_HOST")))
                .andExpect(jsonPath("$.rows[*].wrongFinalAnswers", contains(0, 2)));
        mvc.perform(get("/api/seats/me/results").cookie(alex))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("FINISHED"))
                .andExpect(jsonPath("$.myPlayerId").value(alexId))
                .andExpect(jsonPath("$.endedRounds", contains(1, 2)))
                .andExpect(jsonPath("$.standings[0].nickname").value("Alex"))
                .andExpect(jsonPath("$.standings[0].totalPoints").value(750))
                .andExpect(jsonPath("$.standings[0].rounds[*].points", contains(750, 0)))
                .andExpect(jsonPath("$.standings[1].nickname").value("Bo"))
                .andExpect(jsonPath("$.standings[1].totalPoints").value(0))
                .andExpect(jsonPath("$.standings[1].rank").value(2));

        mvc.perform(get("/api/seats/me/results")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/sessions/%d/results".formatted(game.sessionId())).header(OWNER_HEADER, game.host() + 1))
                .andExpect(status().isNotFound());
    }

    @Test
    void onceTheGameStartsNobodyNewGetsInButSeatedPlayersKeepTheirSeat() throws Exception {
        Game game = launchGame();
        MvcResult joined = join(game.pin(), "Alex").andReturn();
        Cookie alex = seatCookie(joined);
        startRound(game, 1).andExpect(status().isOk());

        mvc.perform(get("/api/join-codes/" + game.pin()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This game has already started, so new players can't join."));
        join(game.pin(), "Bo").andExpect(status().isConflict());
        join(game.pin(), "Alex", alex)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.playerId").value(longAt(joined, "$.playerId")));
        mvc.perform(get("/api/seats/me").cookie(alex))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("IN_ROUND"));
        mvc.perform(put("/api/seats/me/avatar").cookie(alex).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"avatar\": \"CROSS\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("You can only change your avatar before the game starts."));
        mvc.perform(delete("/api/sessions/%d/players/%d".formatted(game.sessionId(), longAt(joined, "$.playerId")))
                        .header(OWNER_HEADER, game.host()))
                .andExpect(status().isConflict());
    }

    /** LS-7e: players can read the results for an hour after the game; then their cookie opens nothing. */
    @Test
    void aSeatStopsWorkingAnHourAfterTheGameEnds() throws Exception {
        Game game = launchGame(1);
        Cookie alex = seatCookie(join(game.pin(), "Alex").andReturn());
        startRound(game, 1).andExpect(status().isOk());
        endRound(game, 1).andExpect(jsonPath("$.state").value("FINISHED"));

        moveFinishedGameIntoThePast(game, 59);
        for (String path : SEAT_PATHS) {
            mvc.perform(get(path).cookie(alex)).andExpect(status().is(not(401)));
        }

        moveFinishedGameIntoThePast(game, 2);
        for (String path : SEAT_PATHS) {
            mvc.perform(get(path).cookie(alex))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("You're not in this game. Enter the game PIN to join."));
        }
        gameResults(game).andExpect(status().isOk());
    }

    @Test
    void aFinishedGamesPinOpensNothing() throws Exception {
        Game game = launchGame();
        setState(game, "FINISHED");

        mvc.perform(get("/api/join-codes/" + game.pin()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errors[0].field").value("joinCode"));
        join(game.pin(), "Alex").andExpect(status().isNotFound());
    }

    @Test
    void aFullGameTurnsTheNextPlayerAway() throws Exception {
        Game game = launchGame();
        IntStream.rangeClosed(1, Lobby.CAPACITY).forEach(n -> insertPlayer(game, "Player " + n));

        mvc.perform(get("/api/join-codes/" + game.pin())).andExpect(status().isConflict());
        join(game.pin(), "Late")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This game is full. It already has 25 players."));
        assertEquals(Lobby.CAPACITY, activePlayers(game));
    }

    @Test
    void anUnusablePinOrNicknameIsAnsweredUnderItsInput() throws Exception {
        Game game = launchGame();

        mvc.perform(get("/api/join-codes/12345"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Enter the 6-digit game PIN."));
        join(game.pin(), "a".repeat(16))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("nickname"))
                .andExpect(jsonPath("$.message").value("Your nickname can be at most 15 characters."));
    }

    // --- helpers ---

    private record Game(long host, long sessionId, String pin) {
    }

    private Game launchGame() throws Exception {
        return launchGame(1);
    }

    /** A game of {@code rounds} 5-minute rounds, launched by a host of its own. */
    private Game launchGame(int rounds) throws Exception {
        long host = HOSTS.incrementAndGet();
        String roundsJson = IntStream.rangeClosed(1, rounds)
                .mapToObj(n -> """
                        { "roundNumber": %d, "timeLimitMinutes": 5, "problem":
                          { "type": "PREVIEW", "requestedSeed": "%d", "generatorVersion": "dag-v1" } }"""
                        .formatted(n, 10 + n))
                .collect(Collectors.joining(", "));
        MvcResult configuration = mvc.perform(post("/api/game-configurations").header(OWNER_HEADER, host)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "Friday race", "description": null, "difficulty": "EASY",
                                  "mode": "CHALLENGE", "penaltiesEnabled": true, "spectatingEnabled": false,
                                  "rounds": [ %s ] }
                                """.formatted(roundsJson)))
                .andExpect(status().isCreated())
                .andReturn();
        MvcResult session = mvc.perform(post("/api/sessions").header(OWNER_HEADER, host)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"configurationId\": %d }".formatted(longAt(configuration, "$.id"))))
                .andExpect(status().isCreated())
                .andReturn();
        return new Game(host, longAt(session, "$.id"), JsonPath.read(session.getResponse().getContentAsString(),
                "$.joinCode"));
    }

    private ResultActions join(String pin, String nickname, Cookie... cookies) throws Exception {
        MockHttpServletRequestBuilder request = post("/api/seats").contentType(MediaType.APPLICATION_JSON)
                .content("{\"joinCode\": \"%s\", \"nickname\": \"%s\"}".formatted(pin, nickname));
        if (cookies.length > 0) {
            request.cookie(cookies);
        }
        return mvc.perform(request);
    }

    private ResultActions startRound(Game game, int roundNumber) throws Exception {
        return mvc.perform(post("/api/sessions/%d/rounds/%d/start".formatted(game.sessionId(), roundNumber))
                .header(OWNER_HEADER, game.host()));
    }

    private ResultActions endRound(Game game, int roundNumber) throws Exception {
        return mvc.perform(post("/api/sessions/%d/rounds/%d/end".formatted(game.sessionId(), roundNumber))
                .header(OWNER_HEADER, game.host()));
    }

    /** As if the round had started 6 minutes ago, so its 5 minutes are up. Its times move together. */
    private void moveRoundIntoThePast(Game game, int roundNumber) {
        jdbc.update("""
                UPDATE session_rounds
                SET countdown_started_at = countdown_started_at - INTERVAL '6 minutes',
                    started_at = started_at - INTERVAL '6 minutes',
                    deadline_at = deadline_at - INTERVAL '6 minutes'
                WHERE session_id = ? AND round_number = ?
                """, game.sessionId(), roundNumber);
    }

    /** As if the whole finished game had happened this much earlier. Its own times move together. */
    private void moveFinishedGameIntoThePast(Game game, int minutes) {
        jdbc.update("""
                UPDATE game_sessions
                SET launched_at = launched_at - make_interval(mins => ?),
                    host_disconnected_at = host_disconnected_at - make_interval(mins => ?),
                    ended_at = ended_at - make_interval(mins => ?)
                WHERE id = ?
                """, minutes, minutes, minutes, game.sessionId());
    }

    private ResultActions roundResults(Game game, int roundNumber) throws Exception {
        return mvc.perform(get("/api/sessions/%d/rounds/%d/results".formatted(game.sessionId(), roundNumber))
                .header(OWNER_HEADER, game.host()));
    }

    private ResultActions gameResults(Game game) throws Exception {
        return mvc.perform(get("/api/sessions/%d/results".formatted(game.sessionId()))
                .header(OWNER_HEADER, game.host()));
    }

    /**
     * An attempt saved with SQL, since players act through the gameplay
     * endpoints only from LS-5. {@code finishedAtSql} is an SQL expression
     * over the round's columns, or {@code NULL}.
     */
    private void insertAttempt(Game game, int roundNumber, long player, String status, int wrongFinals,
            String finishedAtSql) {
        jdbc.update("""
                INSERT INTO player_attempts (session_id, round_id, participant_id, attempt_revision, status,
                                             incorrect_final_submissions, verified_finished_at, created_at,
                                             updated_at)
                SELECT session_id, id, ?, 1, ?, ?, %s, countdown_started_at, countdown_started_at
                FROM session_rounds WHERE session_id = ? AND round_number = ?
                """.formatted(finishedAtSql), player, status, wrongFinals, game.sessionId(), roundNumber);
    }

    private ResultActions hostList(Game game) throws Exception {
        return mvc.perform(get("/api/sessions/%d/players".formatted(game.sessionId()))
                .header(OWNER_HEADER, game.host()));
    }

    /** The seat cookie the response set, as the browser would keep it. */
    private static Cookie seatCookie(MvcResult result) {
        String header = result.getResponse().getHeader("Set-Cookie");
        String value = header.substring((SEAT_COOKIE + "=").length(), header.indexOf(';'));
        return new Cookie(SEAT_COOKIE, value);
    }

    /**
     * V5 gives a FINISHED game, and only a FINISHED game, an end time. A game
     * finished without playing its rounds is one whose host left at launch and
     * never came back, so V6 and GameSession want it HOST_LEFT.
     */
    private void setState(Game game, String state) {
        boolean finished = state.equals("FINISHED");
        jdbc.update("""
                UPDATE game_sessions SET state = ?, ended_at = CASE WHEN ? THEN launched_at END,
                    end_reason = CASE WHEN ? THEN 'HOST_LEFT' END,
                    host_disconnected_at = CASE WHEN ? THEN launched_at END
                WHERE id = ?
                """, state, finished, finished, finished, game.sessionId());
    }

    private void insertPlayer(Game game, String nickname) {
        byte[] digest = new byte[32];
        RANDOM.nextBytes(digest);
        jdbc.update("""
                INSERT INTO participants (session_id, nickname, avatar, seat_token_digest, joined_at)
                VALUES (?, ?, 'CIRCLE', ?, now())
                """, game.sessionId(), nickname, HexFormat.of().formatHex(digest));
    }

    private long activePlayers(Game game) {
        return jdbc.queryForObject("SELECT count(*) FROM participants WHERE session_id = ? AND removed_at IS NULL",
                Long.class, game.sessionId());
    }

    private static long longAt(MvcResult result, String path) throws Exception {
        Number value = JsonPath.read(result.getResponse().getContentAsString(), path);
        return value.longValue();
    }
}
