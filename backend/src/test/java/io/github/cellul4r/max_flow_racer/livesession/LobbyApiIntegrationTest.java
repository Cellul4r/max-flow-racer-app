package io.github.cellul4r.max_flow_racer.livesession;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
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
import java.util.concurrent.atomic.AtomicLong;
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

import io.github.cellul4r.max_flow_racer.livesession.domain.Lobby;
import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;
import jakarta.servlet.http.Cookie;

/**
 * Joining the lobby for real: HTTP, use cases, the JPA adapter and Postgres.
 * Each test launches its own game through the API, as a host would. Cookies
 * are carried by hand, as a browser would. The host starts rounds through the
 * API; nothing can finish a game before LS-4f, so that state is set with SQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LobbyApiIntegrationTest extends PostgresContainerTest {

    private static final String OWNER_HEADER = "X-Owner-Id";
    private static final String SEAT_COOKIE = "mfr_seat";
    private static final AtomicLong HOSTS = new AtomicLong(950_000);
    private static final SecureRandom RANDOM = new SecureRandom();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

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
        long host = HOSTS.incrementAndGet();
        MvcResult configuration = mvc.perform(post("/api/game-configurations").header(OWNER_HEADER, host)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "Friday race", "description": null, "difficulty": "EASY",
                                  "mode": "CHALLENGE", "penaltiesEnabled": true, "spectatingEnabled": false,
                                  "rounds": [ { "roundNumber": 1, "timeLimitMinutes": 5, "problem":
                                    { "type": "PREVIEW", "requestedSeed": "11", "generatorVersion": "dag-v1" } } ] }
                                """))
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

    /** V5 gives a FINISHED game, and only a FINISHED game, an end time. */
    private void setState(Game game, String state) {
        jdbc.update("""
                UPDATE game_sessions SET state = ?, ended_at = CASE WHEN ? THEN launched_at END WHERE id = ?
                """, state, state.equals("FINISHED"), game.sessionId());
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
