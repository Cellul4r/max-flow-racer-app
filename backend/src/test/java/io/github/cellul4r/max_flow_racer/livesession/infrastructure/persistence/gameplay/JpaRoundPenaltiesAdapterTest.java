package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.gameplay;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
 * Integration test against PostgreSQL: a round answers with its own game's
 * penalty setting (FR-013, FR-078). Two games run side by side; rows are
 * inserted with SQL.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import(JpaRoundPenaltiesAdapter.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JpaRoundPenaltiesAdapterTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.6");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private JpaRoundPenaltiesAdapter adapter;

    @Autowired
    private JdbcTemplate jdbc;

    private long roundWithPenalties;
    private long roundWithout;

    @BeforeEach
    void insertTwoGames() {
        TestAccounts.withIds(jdbc, 42);
        long problem = jdbc.queryForObject("""
                INSERT INTO graph_problems (owner_user_id, difficulty, generation_seed, generator_version,
                                            reference_max_flow)
                VALUES (42, 'EASY', 1, 'v1', 5) RETURNING id
                """, Long.class);
        long without = game("482915", false);
        long with = game("731046", true);
        roundWithPenalties = round(with, problem);
        roundWithout = round(without, problem);
    }

    @AfterEach
    void deleteAllRows() {
        jdbc.execute("TRUNCATE session_rounds, game_sessions, graph_problems RESTART IDENTITY CASCADE");
    }

    @Test
    void eachRoundAnswersWithItsOwnGamesSetting() {
        assertTrue(adapter.hasPenalties(roundWithPenalties));
        assertFalse(adapter.hasPenalties(roundWithout));
    }

    @Test
    void anUnknownRoundHasNoPenalties() {
        assertFalse(adapter.hasPenalties(Long.MAX_VALUE));
    }

    @Test
    void rejectsAMissingRepository() {
        assertThrows(IllegalArgumentException.class, () -> new JpaRoundPenaltiesAdapter(null));
    }

    private long game(String joinCode, boolean penalties) {
        return jdbc.queryForObject("""
                INSERT INTO game_sessions (host_user_id, join_code, title, difficulty, mode, penalties_enabled,
                                           spectating_enabled, state, launched_at)
                VALUES (42, ?, 'Friday race', 'EASY', 'CHALLENGE', ?, false, 'LOBBY', '2026-12-07T09:00:00Z')
                RETURNING id
                """, Long.class, joinCode, penalties);
    }

    private long round(long game, long problem) {
        return jdbc.queryForObject("""
                INSERT INTO session_rounds (session_id, round_number, problem_id, time_limit_minutes, state)
                VALUES (?, 1, ?, 5, 'PENDING') RETURNING id
                """, Long.class, game, problem);
    }
}
