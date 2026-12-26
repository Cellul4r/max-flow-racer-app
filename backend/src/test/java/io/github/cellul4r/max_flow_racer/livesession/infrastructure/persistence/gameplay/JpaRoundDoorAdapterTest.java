package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.gameplay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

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
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import io.github.cellul4r.max_flow_racer.support.TestAccounts;

/**
 * Integration test against PostgreSQL: the round door lets an attempt save in
 * until the round has ended. Racing saves and endings are covered by
 * JpaPlayerAttemptPersistenceAdapterTest, which saves through the door.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import(JpaRoundDoorAdapter.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JpaRoundDoorAdapterTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.6");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private JpaRoundDoorAdapter door;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private long runningRound;
    private long endedRound;

    @BeforeEach
    void insertARunningAndAnEndedRound() {
        TestAccounts.withIds(jdbc, 42);
        long problem = jdbc.queryForObject("""
                INSERT INTO graph_problems (owner_user_id, difficulty, generation_seed, generator_version,
                                            reference_max_flow)
                VALUES (42, 'EASY', 1, 'v1', 5) RETURNING id
                """, Long.class);
        long game = jdbc.queryForObject("""
                INSERT INTO game_sessions (host_user_id, join_code, title, difficulty, mode, penalties_enabled,
                                           spectating_enabled, state, launched_at)
                VALUES (42, '482915', 'Friday race', 'EASY', 'CHALLENGE', true, false, 'IN_ROUND',
                        '2026-12-07T09:00:00Z')
                RETURNING id
                """, Long.class);
        endedRound = jdbc.queryForObject("""
                INSERT INTO session_rounds (session_id, round_number, problem_id, time_limit_minutes, state,
                                            countdown_started_at, started_at, deadline_at, ended_at, end_reason)
                VALUES (?, 1, ?, 5, 'ENDED', '2026-12-07T10:00:00Z', '2026-12-07T10:00:05Z',
                        '2026-12-07T10:05:05Z', '2026-12-07T10:05:05Z', 'TIME_UP')
                RETURNING id
                """, Long.class, game, problem);
        runningRound = jdbc.queryForObject("""
                INSERT INTO session_rounds (session_id, round_number, problem_id, time_limit_minutes, state,
                                            countdown_started_at, started_at, deadline_at)
                VALUES (?, 2, ?, 5, 'ACTIVE', '2026-12-07T10:10:00Z', '2026-12-07T10:10:05Z',
                        '2026-12-07T10:15:05Z')
                RETURNING id
                """, Long.class, game, problem);
    }

    @AfterEach
    void deleteAllRows() {
        jdbc.execute("TRUNCATE session_rounds, game_sessions, graph_problems RESTART IDENTITY CASCADE");
    }

    @Test
    void aRunningRoundLetsTheSaveIn() {
        assertEquals(Boolean.TRUE, inTransaction(runningRound));
    }

    @Test
    void anEndedOrUnknownRoundKeepsTheSaveOut() {
        assertEquals(Boolean.FALSE, inTransaction(endedRound));
        assertEquals(Boolean.FALSE, inTransaction(Long.MAX_VALUE));
    }

    /** Without the save's transaction the lock would end at once, so the door refuses to run alone. */
    @Test
    void theDoorNeedsTheSavesTransaction() {
        assertThrows(IllegalTransactionStateException.class, () -> door.enterIfNotEnded(runningRound));
    }

    private Boolean inTransaction(long round) {
        return new TransactionTemplate(transactionManager).execute(status -> door.enterIfNotEnded(round));
    }
}
