package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.gameplay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import io.github.cellul4r.max_flow_racer.support.TestAccounts;

/**
 * Integration test against PostgreSQL: gameplay asks whether a round is open
 * at the server time, and the answer comes from the round's saved times, not
 * its stored state (FR-042, FR-043). Games and rounds are inserted with SQL.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import(JpaActiveRoundAdapter.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JpaActiveRoundAdapterTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.6");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    /** A 5-minute round: counting down from 10:00:00, open from 10:00:05 until 10:05:05. */
    private static final String TIMES = "'2026-12-07T10:00:00Z', '2026-12-07T10:00:05Z', '2026-12-07T10:05:05Z'";

    @Autowired
    private JpaActiveRoundAdapter adapter;

    @Autowired
    private JdbcTemplate jdbc;

    private long game;
    private long problem;

    @BeforeEach
    void insertAGame() {
        TestAccounts.withIds(jdbc, 42);
        problem = jdbc.queryForObject("""
                INSERT INTO graph_problems (owner_user_id, difficulty, generation_seed, generator_version,
                                            reference_max_flow)
                VALUES (42, 'EASY', 1, 'v1', 5) RETURNING id
                """, Long.class);
        game = jdbc.queryForObject("""
                INSERT INTO game_sessions (host_user_id, join_code, title, difficulty, mode, penalties_enabled,
                                           spectating_enabled, state, launched_at)
                VALUES (42, '482915', 'Friday race', 'EASY', 'CHALLENGE', true, false, 'IN_ROUND',
                        '2026-12-07T09:00:00Z')
                RETURNING id
                """, Long.class);
    }

    @AfterEach
    void deleteAllRows() {
        jdbc.execute("TRUNCATE session_rounds, game_sessions, graph_problems RESTART IDENTITY CASCADE");
    }

    @ParameterizedTest(name = "{0} at {2}: {3}")
    @MethodSource
    void aRoundIsOpenFromItsStartUntilItsDeadline(String state, String columns, String now, boolean open) {
        long round = round(state, columns);

        assertEquals(open, adapter.isOpen(round, Instant.parse(now)));
    }

    static Stream<Arguments> aRoundIsOpenFromItsStartUntilItsDeadline() {
        String started = "countdown_started_at, started_at, deadline_at";
        return Stream.of(
                Arguments.of("PENDING", "", "2026-12-07T10:02:00Z", false),
                Arguments.of("COUNTDOWN", started, "2026-12-07T10:00:04Z", false),
                Arguments.of("COUNTDOWN", started, "2026-12-07T10:00:05Z", true),
                Arguments.of("ACTIVE", started, "2026-12-07T10:00:05Z", true),
                Arguments.of("ACTIVE", started, "2026-12-07T10:05:04.999999Z", true),
                Arguments.of("ACTIVE", started, "2026-12-07T10:05:05Z", false),
                Arguments.of("ACTIVE", started, "2026-12-07T10:07:00Z", false));
    }

    @Test
    void aRoundTheHostEndedIsClosedBeforeItsDeadline() {
        long round = jdbc.queryForObject("""
                INSERT INTO session_rounds (session_id, round_number, problem_id, time_limit_minutes, state,
                                            countdown_started_at, started_at, deadline_at, ended_at, end_reason)
                VALUES (?, 1, ?, 5, 'ENDED', %s, '2026-12-07T10:03:00Z', 'HOST') RETURNING id
                """.formatted(TIMES), Long.class, game, problem);

        assertFalse(adapter.isOpen(round, Instant.parse("2026-12-07T10:03:30Z")));
    }

    @Test
    void anUnknownRoundIsNotOpen() {
        assertFalse(adapter.isOpen(Long.MAX_VALUE, Instant.parse("2026-12-07T10:02:00Z")));
    }

    @ParameterizedTest(name = "{0} at {2}: {3}")
    @MethodSource
    void aRoundHasStartedOnceItsCountdownIsOver(String state, String columns, String now, boolean started) {
        long round = round(state, columns);

        assertEquals(started, adapter.hasStarted(round, Instant.parse(now)));
    }

    static Stream<Arguments> aRoundHasStartedOnceItsCountdownIsOver() {
        String started = "countdown_started_at, started_at, deadline_at";
        return Stream.of(
                Arguments.of("PENDING", "", "2026-12-07T10:02:00Z", false),
                Arguments.of("COUNTDOWN", started, "2026-12-07T10:00:04Z", false),
                Arguments.of("COUNTDOWN", started, "2026-12-07T10:00:05Z", true),
                Arguments.of("ACTIVE", started, "2026-12-07T10:07:00Z", true));
    }

    @Test
    void aRoundThatEndedHasStillStarted() {
        long round = jdbc.queryForObject("""
                INSERT INTO session_rounds (session_id, round_number, problem_id, time_limit_minutes, state,
                                            countdown_started_at, started_at, deadline_at, ended_at, end_reason)
                VALUES (?, 1, ?, 5, 'ENDED', %s, '2026-12-07T10:03:00Z', 'HOST') RETURNING id
                """.formatted(TIMES), Long.class, game, problem);

        assertTrue(adapter.hasStarted(round, Instant.parse("2026-12-07T10:03:30Z")));
    }

    @Test
    void anUnknownRoundHasNotStarted() {
        assertFalse(adapter.hasStarted(Long.MAX_VALUE, Instant.parse("2026-12-07T10:02:00Z")));
    }

    @Test
    void rejectsAMissingTime() {
        assertThrows(IllegalArgumentException.class, () -> adapter.isOpen(1, null));
        assertThrows(IllegalArgumentException.class, () -> adapter.hasStarted(1, null));
    }

    private long round(String state, String columns) {
        String names = columns.isEmpty() ? "" : ", " + columns;
        String values = columns.isEmpty() ? "" : ", " + TIMES;
        return jdbc.queryForObject("""
                INSERT INTO session_rounds (session_id, round_number, problem_id, time_limit_minutes, state%s)
                VALUES (?, 1, ?, 5, ?%s) RETURNING id
                """.formatted(names, values), Long.class, game, problem, state);
    }
}
