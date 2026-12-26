package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.gameplay;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import io.github.cellul4r.max_flow_racer.livesession.domain.player.SeatToken;
import io.github.cellul4r.max_flow_racer.support.TestAccounts;

/**
 * Integration test against PostgreSQL: gameplay finds the player behind a seat
 * cookie and a round of their own game by its number (NFR-020, NFR-025).
 * Two games each have rounds 1 and 2; rows are inserted with SQL.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import(JpaPlayerRoundAdapter.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JpaPlayerRoundAdapterTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.6");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final Instant NOW = Instant.parse("2026-12-07T12:00:00Z");
    private static final String ANA_SEAT = "A".repeat(43);
    private static final String REMOVED_SEAT = "R".repeat(43);
    private static final String UNKNOWN_SEAT = "U".repeat(43);

    /** The adapter reads the time from the application's clock; here it stands still. */
    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired
    private JpaPlayerRoundAdapter adapter;

    @Autowired
    private JdbcTemplate jdbc;

    private long gameA;
    private long ana;
    private long gameARound2;

    @BeforeEach
    void insertTwoGames() {
        TestAccounts.withIds(jdbc, 42);
        long problem = jdbc.queryForObject("""
                INSERT INTO graph_problems (owner_user_id, difficulty, generation_seed, generator_version,
                                            reference_max_flow)
                VALUES (42, 'EASY', 1, 'v1', 5) RETURNING id
                """, Long.class);
        gameA = game("482915");
        long gameB = game("731046");
        round(gameB, 1, problem);
        round(gameB, 2, problem);
        round(gameA, 1, problem);
        gameARound2 = round(gameA, 2, problem);
        ana = player(gameA, "Ana", ANA_SEAT, false);
        player(gameA, "Ben", REMOVED_SEAT, true);
    }

    @AfterEach
    void deleteAllRows() {
        jdbc.execute("TRUNCATE participants, session_rounds, game_sessions, graph_problems RESTART IDENTITY CASCADE");
    }

    @Test
    void findsTheActivePlayerByTheirSeatToken() {
        assertEquals(Optional.of(ana), adapter.findActivePlayer(ANA_SEAT));
    }

    @Test
    void aRemovedPlayersSeatNoLongerWorks() {
        assertEquals(Optional.empty(), adapter.findActivePlayer(REMOVED_SEAT));
    }

    /** LS-7e: the same rule as live-session's own lookup, so a player can't act where they can't look. */
    @Test
    void aFinishedGamesSeatWorksForLessThanAnHour() {
        finishGameA(NOW.minus(Duration.ofHours(1)).plusMillis(1));
        assertEquals(Optional.of(ana), adapter.findActivePlayer(ANA_SEAT));

        finishGameA(NOW.minus(Duration.ofHours(1)));
        assertEquals(Optional.empty(), adapter.findActivePlayer(ANA_SEAT));
    }

    @Test
    void anUnknownOrMalformedTokenFindsNoOne() {
        assertEquals(Optional.empty(), adapter.findActivePlayer(UNKNOWN_SEAT));
        assertEquals(Optional.empty(), adapter.findActivePlayer("not-a-token"));
        assertEquals(Optional.empty(), adapter.findActivePlayer(""));
    }

    @Test
    void findsTheRoundByNumberInThePlayersOwnGame() {
        assertEquals(Optional.of(gameARound2), adapter.findRoundOfPlayer(ana, 2),
                "game A's round 2, never game B's, which was inserted first");
    }

    @Test
    void aRoundNumberTheGameDoesNotHaveFindsNothing() {
        assertEquals(Optional.empty(), adapter.findRoundOfPlayer(ana, 3));
        assertEquals(Optional.empty(), adapter.findRoundOfPlayer(Long.MAX_VALUE, 1), "an unknown player");
    }

    private void finishGameA(Instant endedAt) {
        jdbc.update("UPDATE game_sessions SET state = 'FINISHED', ended_at = ?, end_reason = 'COMPLETED' WHERE id = ?",
                Timestamp.from(endedAt), gameA);
    }

    private long game(String joinCode) {
        return jdbc.queryForObject("""
                INSERT INTO game_sessions (host_user_id, join_code, title, difficulty, mode, penalties_enabled,
                                           spectating_enabled, state, launched_at)
                VALUES (42, ?, 'Friday race', 'EASY', 'CHALLENGE', true, false, 'LOBBY', '2026-12-07T09:00:00Z')
                RETURNING id
                """, Long.class, joinCode);
    }

    private long round(long game, int roundNumber, long problem) {
        return jdbc.queryForObject("""
                INSERT INTO session_rounds (session_id, round_number, problem_id, time_limit_minutes, state)
                VALUES (?, ?, ?, 5, 'PENDING') RETURNING id
                """, Long.class, game, roundNumber, problem);
    }

    private long player(long game, String nickname, String seatToken, boolean removed) {
        return jdbc.queryForObject("""
                INSERT INTO participants (session_id, nickname, avatar, seat_token_digest, joined_at, removed_at)
                VALUES (?, ?, 'STAR', ?, '2026-12-07T09:30:00Z', %s) RETURNING id
                """.formatted(removed ? "'2026-12-07T09:40:00Z'" : "NULL"),
                Long.class, game, nickname, new SeatToken(seatToken).digest().value());
    }
}
