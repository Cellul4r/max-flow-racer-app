package io.github.cellul4r.max_flow_racer.config.limits;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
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

import io.github.cellul4r.max_flow_racer.support.PretendTime;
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

    private final PretendTime time = new PretendTime();
    private final AtomicInteger reachedTheServer = new AtomicInteger();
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
                int status = send(CHECK_PIN, 404, SCHOOL, () -> {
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

    /** Teachers don't become more when a test has more players. */
    @Test
    void onlyTheLimitsOfPlayersGrowWithThePlayers() throws Exception {
        filter = filterFor(500);

        assertEquals(1_000, howManyReachTheServer(JOIN, 201, 2_000));
        assertEquals(500, howManyReachTheServer(CHECK_PIN, 404, 2_000));
        assertEquals(30, howManyReachTheServer(REGISTER, 201, 2_000));
        assertEquals(30, howManyReachTheServer(TO_GOOGLE, 302, 2_000));
    }

    @Test
    void anotherAddressDoesNotHaveToWait() throws Exception {
        howManyReachTheServer(CHECK_PIN, 404, 1_000);

        assertEquals(404, send(CHECK_PIN, 404, "198.51.100.4").getStatus());
    }

    /** Wrong passwords too (owner, 2026-12-27). */
    @ParameterizedTest
    @CsvSource({"POST /api/login, 401", "GET /api/seats/me, 200", "GET /api/seats/me, 401",
            "DELETE /api/seats/me, 204", "GET /api/seats, 405", "POST /api/new-password, 410"})
    void everythingElseHasNoLimit(String request, int status) throws Exception {
        assertEquals(1_000, howManyReachTheServer(request, status, 1_000));
    }

    @Test
    void somethingUnexpectedIsPassedOn() throws Exception {
        var broken = new MockHttpServletResponse();

        assertEquals("broken", assertThrows(IllegalStateException.class,
                () -> filter.doFilter(request(CHECK_PIN, SCHOOL), broken, (request, response) -> {
                    throw new IllegalStateException("broken");
                })).getMessage());
        assertNull(broken.getHeader("Retry-After"));
    }

    private TooManyRequestsFilter filterFor(int playersPerAddress) {
        return new TooManyRequestsFilter(
                new Limits(playersPerAddress, "https://race.example.com", new JsonMapper()),
                new Counters(1_000, time));
    }

    private int howManyReachTheServer(String request, int answer, int tries) throws Exception {
        int before = reachedTheServer.get();
        for (int i = 0; i < tries; i++) {
            send(request, answer, SCHOOL);
        }
        return reachedTheServer.get() - before;
    }

    /** Sends "GET /address" from there to a server that would give this answer. */
    private MockHttpServletResponse send(String request, int answer, String address) throws Exception {
        return send(request, answer, address, () -> { });
    }

    /** The same, with something that happens before the server answers. */
    private MockHttpServletResponse send(String request, int answer, String address, Pause beforeTheAnswer)
            throws Exception {
        var response = new MockHttpServletResponse();
        filter.doFilter(request(request, address), response, (seen, reply) -> {
            reachedTheServer.incrementAndGet();
            try {
                beforeTheAnswer.happen();
            } catch (InterruptedException stopped) {
                throw new IllegalStateException(stopped);
            }
            response.setStatus(answer);
        });
        return response;
    }

    @FunctionalInterface
    private interface Pause {
        void happen() throws InterruptedException;
    }

    private static MockHttpServletRequest request(String request, String address) {
        String[] methodAndUrl = request.split(" ");
        var sent = new MockHttpServletRequest(methodAndUrl[0], methodAndUrl[1]);
        sent.setRemoteAddr(address);
        return sent;
    }
}
