package io.github.cellul4r.max_flow_racer.config.limits;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;

import io.github.cellul4r.max_flow_racer.support.PretendTime;
import jakarta.servlet.http.Cookie;
import tools.jackson.databind.json.JsonMapper;

/**
 * Who has to wait, and who never has to (SEC-4), for 5 classes behind one
 * address. A pretend server gives the answers, and a pretend clock the time.
 */
class TooManyRequestsFilterTest {
    private static final int PLAYERS = 125;
    private static final String SCHOOL = "203.0.113.7";
    private static final String CHECK_PIN = "GET /api/join-codes/042719";
    private static final String JOIN = "POST /api/seats";
    private static final String REGISTER = "POST /api/accounts";
    private static final String FORGOT_PASSWORD = "POST /api/forgot-password";
    private static final String TO_GOOGLE = "GET /api/login/google";
    private static final String NEW_NETWORK = "POST /api/problem-previews";
    private static final String OPEN_LIVE = "GET /api/live";
    private static final String MOVE = "POST /api/seats/me/rounds/1/attempt/moves";
    private static final String LAUNCH = "POST /api/sessions";
    private static final String SAVE_NEW = "POST /api/game-configurations";
    private static final String SAVE_AGAIN = "PUT /api/game-configurations/7";
    private static final Sender ANN = Sender.player(seatToken(1));
    private static final Sender BEN = Sender.player(seatToken(2));
    private static final Sender TEACHER = Sender.host(41);

    private final PretendTime time = new PretendTime();
    private final AtomicInteger reachedTheServer = new AtomicInteger();
    private Counters counters;
    private TooManyRequestsFilter filter = filterFor(PLAYERS);

    @Test
    void aGuesserOfGamePinsIsStopped() throws Exception {
        assertEquals(PLAYERS, howManyReachTheServer(CHECK_PIN, 404, 1_000));

        MockHttpServletResponse refused = send(CHECK_PIN, 204, SCHOOL);

        assertEquals(429, refused.getStatus());
        assertEquals("6", refused.getHeader("Retry-After"));
        assertEquals("application/json", refused.getContentType());
        String sentence = "Too many wrong game PINs were tried here. Please try again in 6 seconds.";
        assertEquals("{\"message\":\"" + sentence + "\",\"errors\":[{\"field\":\"joinCode\",\"message\":\"" + sentence
                + "\"}]}", refused.getContentAsString());
    }

    @Test
    void waitingAlwaysHelps() throws Exception {
        howManyReachTheServer(CHECK_PIN, 404, 1_000);

        time.forward(Duration.ofSeconds(6));

        assertEquals(1, howManyReachTheServer(CHECK_PIN, 404, 10));
    }

    @Test
    void aRightPinIsFree() throws Exception {
        assertEquals(1_000, howManyReachTheServer(CHECK_PIN, 204, 1_000));
    }

    /** Joining tells a guesser the same as checking the PIN first, and so does asking only for the headers. */
    @ParameterizedTest
    @ValueSource(strings = {JOIN, "HEAD /api/join-codes/042719", "GET /api/join-codes/%30%34%32%37%31%39"})
    void thereIsNoOtherWayToGuess(String guess) throws Exception {
        howManyReachTheServer(CHECK_PIN, 404, PLAYERS);

        assertEquals(0, howManyReachTheServer(guess, 404, 10));
    }

    /**
     * Nobody gets an answer before all the others have arrived or been
     * refused. Counting only after the answer would let all of them through.
     */
    @Test
    void guessingAtTheSameMomentDoesNotHelp() throws Exception {
        int guesses = 200;
        var arrivedOrRefused = new CountDownLatch(guesses);
        List<Callable<Integer>> all = new ArrayList<>();
        for (int i = 0; i < guesses; i++) {
            all.add(() -> {
                int status = send(CHECK_PIN, 404, Sender.at(SCHOOL), () -> {
                    arrivedOrRefused.countDown();
                    arrivedOrRefused.await(10, TimeUnit.SECONDS);
                }).getStatus();
                if (status == 429) {
                    arrivedOrRefused.countDown();
                }
                return status;
            });
        }

        int stopped = 0;
        try (ExecutorService guessers = Executors.newVirtualThreadPerTaskExecutor()) {
            for (Future<Integer> answer : guessers.invokeAll(all)) {
                stopped += answer.get() == 429 ? 1 : 0;
            }
        }

        assertEquals(guesses - PLAYERS, stopped);
        assertEquals(PLAYERS, reachedTheServer.get());
    }

    /** The whole class can join twice, for example after the host started a new game. */
    @Test
    void aFloodOfNewPlayersIsStopped() throws Exception {
        assertEquals(2 * PLAYERS, howManyReachTheServer(JOIN, 201, 1_000));

        MockHttpServletResponse refused = send(JOIN, 201, SCHOOL);

        String sentence = "Many players are joining right now. Please try again in 1 second.";
        assertEquals("{\"message\":\"" + sentence + "\",\"errors\":[{\"field\":\"nickname\",\"message\":\"" + sentence
                + "\"}]}", refused.getContentAsString());
    }

    /** 200 is the player's own seat again, and with 400 or 409 there is no seat. */
    @ParameterizedTest
    @ValueSource(ints = {200, 400, 409, 500})
    void onlyANewSeatCounts(int status) throws Exception {
        assertEquals(1_000, howManyReachTheServer(JOIN, status, 1_000));
    }

    @Test
    void aRefusedPlayerDoesNotUseUpTheOtherLimits() throws Exception {
        howManyReachTheServer(JOIN, 201, 1_000);

        assertEquals(204, send(CHECK_PIN, 204, SCHOOL).getStatus());
    }

    /** A workshop of 30 teachers can register together. Each account means an email and a slow password hash. */
    @Test
    void registeringAgainAndAgainIsStopped() throws Exception {
        assertEquals(30, howManyReachTheServer(REGISTER, 201, 100));

        MockHttpServletResponse refused = send(REGISTER, 201, SCHOOL);

        assertEquals(429, refused.getStatus());
        assertEquals("120", refused.getHeader("Retry-After"));
        assertEquals("{\"message\":\"You did this very often. Please try again in 2 minutes.\"}",
                refused.getContentAsString());
    }

    @Test
    void registeringAndForgettingThePasswordCountTogether() throws Exception {
        assertEquals(20, howManyReachTheServer(REGISTER, 201, 20));

        assertEquals(10, howManyReachTheServer(FORGOT_PASSWORD, 202, 100));
    }

    /** 409 says that this email has an account, so it counts: nobody may ask that for a long list of people. */
    @Test
    void askingWhoHasAnAccountIsStopped() throws Exception {
        assertEquals(30, howManyReachTheServer(REGISTER, 409, 100));
    }

    /** A mistyped email or a password that is too short makes no account and no email. */
    @ParameterizedTest
    @CsvSource({"POST /api/accounts, 400", "POST /api/accounts, 503", "POST /api/forgot-password, 400",
            "GET /api/accounts, 405"})
    void whatChangesNothingIsFree(String request, int status) throws Exception {
        assertEquals(1_000, howManyReachTheServer(request, status, 1_000));
    }

    /** Each click saves a row for 10 minutes. The browser shows a page here, and could do nothing with JSON. */
    @Test
    void goingToGoogleAgainAndAgainLeadsBackToTheLoginPage() throws Exception {
        assertEquals(30, howManyReachTheServer(TO_GOOGLE, 302, 100));

        MockHttpServletResponse refused = send(TO_GOOGLE, 302, SCHOOL);
        assertEquals("https://race.example.com/login?google=try-later", refused.getRedirectedUrl());

        time.forward(Duration.ofMinutes(1));
        assertEquals(2, howManyReachTheServer(TO_GOOGLE, 302, 100));
    }

    /** The whole school can lose the Wi-Fi 4 times, and everyone connects again at the same moment. */
    @Test
    void aFloodOfLiveConnectionsIsStopped() throws Exception {
        assertEquals(4 * PLAYERS, howManyReachTheServer(OPEN_LIVE, 101, 1_000));

        MockHttpServletResponse refused = send(OPEN_LIVE, 101, SCHOOL);

        assertEquals(429, refused.getStatus());
        assertEquals("{\"message\":\"Many pages are connecting right now. Please try again in 1 second.\"}",
                refused.getContentAsString());
        time.forward(Duration.ofMinutes(1));
        assertEquals(4 * PLAYERS, howManyReachTheServer(OPEN_LIVE, 101, 1_000));
    }

    /** Every player of 5 classes can ask twice at the same moment. */
    @Test
    void aFloodOfNewNetworksIsStopped() throws Exception {
        assertEquals(2 * PLAYERS, howManyReachTheServer(NEW_NETWORK, 200, 1_000));

        MockHttpServletResponse refused = send(NEW_NETWORK, 200, SCHOOL);

        assertEquals(429, refused.getStatus());
        assertEquals("{\"message\":\"You did this very often. Please try again in 1 second.\"}",
                refused.getContentAsString());
        time.forward(Duration.ofMinutes(1));
        assertEquals(PLAYERS, howManyReachTheServer(NEW_NETWORK, 200, 1_000));
    }

    @Test
    void aPlayerWhoIsTooFastWaitsASecond() throws Exception {
        assertEquals(60, howManyReachTheServer(MOVE, 200, 1_000, ANN));

        MockHttpServletResponse refused = send(MOVE, 200, ANN);

        assertEquals(429, refused.getStatus());
        assertEquals("1", refused.getHeader("Retry-After"));
        assertEquals("{\"message\":\"You're going too fast. Please try again in 1 second.\"}",
                refused.getContentAsString());
        time.forward(Duration.ofSeconds(1));
        assertEquals(3, howManyReachTheServer(MOVE, 200, 1_000, ANN));
    }

    /** A new avatar is sent to the whole lobby, so it counts like a move (owner, 2026-12-28). */
    @ParameterizedTest
    @ValueSource(strings = {MOVE, "POST /api/seats/me/rounds/2/attempt/undo", "POST /api/seats/me/rounds/1/attempt/redo",
            "POST /api/seats/me/rounds/1/attempt/move-to-step", "POST /api/seats/me/rounds/1/attempt/restart",
            "POST /api/seats/me/rounds/1/attempt/final-answer", "PUT /api/seats/me/avatar"})
    void everythingAPlayerDoesCountsTogether(String action) throws Exception {
        assertEquals(20, howManyReachTheServer(action, 200, 20, ANN));

        assertEquals(40, howManyReachTheServer(MOVE, 200, 100, ANN));
    }

    /** Checking a wrong move costs the server as much as a right one. */
    @ParameterizedTest
    @ValueSource(ints = {400, 401, 404, 409, 500})
    void aRefusedMoveCountsToo(int status) throws Exception {
        assertEquals(60, howManyReachTheServer(MOVE, status, 1_000, ANN));
    }

    /** They sit in the same classroom, behind the same address. */
    @Test
    void oneFastPlayerNeverSlowsDownAnother() throws Exception {
        howManyReachTheServer(MOVE, 200, 1_000, ANN);

        assertEquals(60, howManyReachTheServer(MOVE, 200, 1_000, BEN));
    }

    /** The controller sees the first seat cookie only, and Spring decodes it before: %73 is an s. */
    @Test
    void aPlayerCannotLookLikeSomeoneElseByWritingTheirSeatDifferently() throws Exception {
        howManyReachTheServer(MOVE, 200, 1_000, ANN);

        String encoded = seatToken(1).replace("s", "%73");
        assertEquals(0, howManyReachTheServer(MOVE, 200, 10, Sender.player(encoded)));
        var twoSeats = new Sender(SCHOOL, null,
                List.of(new Cookie("mfr_seat", seatToken(1)), new Cookie("mfr_seat", seatToken(3))));
        assertEquals(0, howManyReachTheServer(MOVE, 200, 10, twoSeats));
    }

    /** The server answers 401 to them. Nothing is counted, so nothing is kept in the memory either. */
    @Test
    void whatCannotBeASeatIsNotCounted() throws Exception {
        for (String madeUp : List.of("", "short", "x".repeat(8_000), "%zz", "a".repeat(42) + "!")) {
            assertEquals(100, howManyReachTheServer(MOVE, 401, 100, Sender.player(madeUp)));
        }
        assertEquals(100, howManyReachTheServer(MOVE, 401, 100, Sender.at(SCHOOL)));

        assertEquals(0, counters.kept());
    }

    /**
     * Anybody can make up seats, and each looks like a new player. They must
     * not push out the empty bucket of someone who guesses game PINs.
     */
    @Test
    void madeUpSeatsDoNotGiveAGuesserNewGuesses() throws Exception {
        howManyReachTheServer(CHECK_PIN, 404, 1_000);

        for (int seat = 0; seat < 20_000; seat++) {
            howManyReachTheServer(MOVE, 401, 5, Sender.player(seatToken(seat)));
        }

        assertEquals(0, howManyReachTheServer(CHECK_PIN, 404, 10));
    }

    @Test
    void launchingAgainAndAgainIsStopped() throws Exception {
        assertEquals(30, howManyReachTheServer(LAUNCH, 201, 100, TEACHER));

        MockHttpServletResponse refused = send(LAUNCH, 201, TEACHER);

        assertEquals(429, refused.getStatus());
        assertEquals("120", refused.getHeader("Retry-After"));
        assertEquals("{\"message\":\"You did this very often. Please try again in 2 minutes.\"}",
                refused.getContentAsString());
    }

    @Test
    void savingNewAndChangedGamesCountsTogether() throws Exception {
        assertEquals(25, howManyReachTheServer(SAVE_NEW, 201, 25, TEACHER));
        assertEquals(35, howManyReachTheServer(SAVE_AGAIN, 200, 100, TEACHER));

        assertEquals("{\"message\":\"You did this very often. Please try again in 1 minute.\"}",
                send(SAVE_NEW, 201, TEACHER).getContentAsString());
        assertEquals(201, send(LAUNCH, 201, TEACHER).getStatus(), "launching has a limit of its own");
    }

    /** Mistyped, gone, changed somewhere else, or deleted: nothing was saved. */
    @ParameterizedTest
    @CsvSource({"POST /api/sessions, 404", "POST /api/sessions, 400", "POST /api/sessions, 503",
            "POST /api/game-configurations, 400", "PUT /api/game-configurations/7, 400",
            "PUT /api/game-configurations/7, 404", "PUT /api/game-configurations/7, 409",
            "DELETE /api/game-configurations/7, 204", "GET /api/game-configurations, 200",
            "GET /api/game-configurations/7, 200", "POST /api/sessions/7/rounds/1/start, 200",
            "POST /api/sessions/7/end, 200"})
    void aHostWhoSavesNothingNeverWaits(String request, int status) throws Exception {
        assertEquals(1_000, howManyReachTheServer(request, status, 1_000, TEACHER));
    }

    /** Going home, or to a phone, gives nobody a new limit, and nobody's limit stops a colleague. */
    @ParameterizedTest
    @ValueSource(strings = {LAUNCH, SAVE_NEW})
    void aHostsLimitFollowsTheirLoginAndNotTheirAddress(String request) throws Exception {
        howManyReachTheServer(request, 201, 100, TEACHER);

        assertEquals(429, send(request, 201, new Sender("198.51.100.4", 41L, List.of())).getStatus());
        assertEquals(201, send(request, 201, Sender.host(42)).getStatus());
    }

    /** The server asks them to log in. */
    @Test
    void whoeverIsNotLoggedInIsNotCounted() throws Exception {
        assertEquals(100, howManyReachTheServer(LAUNCH, 401, 100, Sender.at(SCHOOL)));

        assertEquals(0, counters.kept());
    }

    /** Teachers don't become more when a test has more players. */
    @Test
    void onlyTheLimitsOfPlayersGrowWithThePlayers() throws Exception {
        filter = filterFor(500);

        assertEquals(1_000, howManyReachTheServer(JOIN, 201, 2_000));
        assertEquals(500, howManyReachTheServer(CHECK_PIN, 404, 2_000));
        assertEquals(30, howManyReachTheServer(REGISTER, 201, 2_000));
        assertEquals(30, howManyReachTheServer(TO_GOOGLE, 302, 2_000));
        assertEquals(1_000, howManyReachTheServer(NEW_NETWORK, 200, 2_000));
        assertEquals(2_000, howManyReachTheServer(OPEN_LIVE, 101, 3_000));
        assertEquals(60, howManyReachTheServer(MOVE, 200, 2_000, ANN));
        assertEquals(30, howManyReachTheServer(LAUNCH, 201, 2_000, TEACHER));
        assertEquals(60, howManyReachTheServer(SAVE_NEW, 201, 2_000, TEACHER));
    }

    @Test
    void anotherAddressDoesNotHaveToWait() throws Exception {
        howManyReachTheServer(CHECK_PIN, 404, 1_000);

        assertEquals(404, send(CHECK_PIN, 404, "198.51.100.4").getStatus());
    }

    /**
     * Wrong passwords too (owner, 2026-12-27). A live connection that another
     * website tries to open (403) must not use up the school's number.
     */
    @ParameterizedTest
    @CsvSource({"POST /api/login, 401", "GET /api/seats/me, 200", "GET /api/seats/me, 401",
            "DELETE /api/seats/me, 204", "GET /api/seats, 405", "POST /api/problem-previews, 400",
            "GET /api/seats/me/rounds/1/attempt, 200", "POST /api/new-password, 410", "GET /api/live, 403",
            "GET /api/live, 400"})
    void everythingElseHasNoLimit(String request, int status) throws Exception {
        assertEquals(1_000, howManyReachTheServer(request, status, 1_000));
    }

    @Test
    void somethingUnexpectedIsPassedOn() throws Exception {
        var broken = new MockHttpServletResponse();

        assertEquals("broken", assertThrows(IllegalStateException.class,
                () -> filter.doFilter(request(CHECK_PIN, Sender.at(SCHOOL)), broken, (request, response) -> {
                    throw new IllegalStateException("broken");
                })).getMessage());
        assertNull(broken.getHeader("Retry-After"));
    }

    private TooManyRequestsFilter filterFor(int playersPerAddress) {
        Map<CountedFor, Integer> most = new EnumMap<>(CountedFor.class);
        for (CountedFor whom : CountedFor.values()) {
            most.put(whom, 1_000);
        }
        counters = new Counters(most, time);
        return new TooManyRequestsFilter(
                new Limits(playersPerAddress, "https://race.example.com", new JsonMapper()), counters);
    }

    private int howManyReachTheServer(String request, int answer, int tries) throws Exception {
        return howManyReachTheServer(request, answer, tries, Sender.at(SCHOOL));
    }

    private int howManyReachTheServer(String request, int answer, int tries, Sender sender) throws Exception {
        int before = reachedTheServer.get();
        for (int i = 0; i < tries; i++) {
            send(request, answer, sender);
        }
        return reachedTheServer.get() - before;
    }

    /** Sends "GET /address" from there to a server that would give this answer. */
    private MockHttpServletResponse send(String request, int answer, String address) throws Exception {
        return send(request, answer, Sender.at(address));
    }

    private MockHttpServletResponse send(String request, int answer, Sender sender) throws Exception {
        return send(request, answer, sender, () -> { });
    }

    /** The same, with something that happens before the server answers. */
    private MockHttpServletResponse send(String request, int answer, Sender sender, Pause beforeTheAnswer)
            throws Exception {
        var response = new MockHttpServletResponse();
        if (sender.account() != null) {
            SecurityContextHolder.setContext(new SecurityContextImpl(UsernamePasswordAuthenticationToken
                    .authenticated(Long.toString(sender.account()), null, List.of())));
        }
        try {
            filter.doFilter(request(request, sender), response, (seen, reply) -> {
                reachedTheServer.incrementAndGet();
                try {
                    beforeTheAnswer.happen();
                } catch (InterruptedException stopped) {
                    throw new IllegalStateException(stopped);
                }
                response.setStatus(answer);
            });
        } finally {
            SecurityContextHolder.clearContext();
        }
        return response;
    }

    @FunctionalInterface
    private interface Pause {
        void happen() throws InterruptedException;
    }

    /** Who sends a request: from which address, with which login if any, and with which cookies. */
    private record Sender(String address, Long account, List<Cookie> cookies) {
        static Sender at(String address) {
            return new Sender(address, null, List.of());
        }

        static Sender player(String seat) {
            return new Sender(SCHOOL, null, List.of(new Cookie("mfr_seat", seat)));
        }

        static Sender host(long account) {
            return new Sender(SCHOOL, account, List.of());
        }
    }

    /** What the seat cookie of a player holds. */
    private static String seatToken(int number) {
        return "seat-%038d".formatted(number);
    }

    private static MockHttpServletRequest request(String request, Sender sender) {
        String[] methodAndUrl = request.split(" ");
        var sent = new MockHttpServletRequest(methodAndUrl[0], methodAndUrl[1]);
        sent.setRemoteAddr(sender.address());
        sent.setCookies(sender.cookies().toArray(Cookie[]::new));
        return sent;
    }
}
