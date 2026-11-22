package io.github.cellul4r.max_flow_racer.persistence;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers
class GraphAndConfigurationMigrationTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.6");

    private String schema;
    private Flyway flyway;
    private Connection connection;

    @BeforeEach
    void migrateIsolatedSchema() throws SQLException {
        schema = "migration_" + UUID.randomUUID().toString().replace("-", "");
        flyway = Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .schemas(schema)
                .defaultSchema(schema)
                .locations("classpath:db/migration")
                .load();
        assertEquals(1, flyway.migrate().migrationsExecuted);
        connection = connect();
        connection.setSchema(schema);
        execute("""
                INSERT INTO graph_problems (owner_user_id, difficulty, generation_seed, generator_version, reference_max_flow)
                VALUES (42, 'EASY', -9223372036854775808, ' v1 ', 0),
                       (42, 'HARD', 9223372036854775807, 'v1', 9223372036854775807)
                """);
        execute("""
                INSERT INTO graph_nodes (problem_id, node_key, node_order, role)
                VALUES (1, 1, 1, 'SOURCE'), (1, 2, 2, 'SINK'), (1, 3, 3, 'INTERNAL'),
                       (2, 1, 1, 'SOURCE'), (2, 2, 2, 'SINK'), (2, 3, 3, 'INTERNAL')
                """);
        execute("""
                INSERT INTO graph_edges (problem_id, edge_key, edge_order, from_node_key, to_node_key, capacity)
                VALUES (1, 1, 1, 1, 2, 1)
                """);
        execute("""
                INSERT INTO game_configurations
                    (owner_user_id, title, difficulty, mode, penalties_enabled, spectating_enabled,
                     created_at, updated_at)
                VALUES (42, ' Title ', 'EASY', 'GUIDED', false, true, '2026-01-01Z', '2026-01-01Z'),
                       (42, ' Title ', 'HARD', 'CHALLENGE', true, false, '2026-01-01Z', '2026-01-02Z')
                """);
        execute("INSERT INTO round_configurations VALUES (1, 1, 1, 1)");
    }

    @AfterEach
    void dropIsolatedSchema() throws SQLException {
        if (connection != null) {
            connection.close();
        }
        if (schema != null) {
            try (var cleanup = connect(); var statement = cleanup.createStatement()) {
                statement.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
            }
        }
    }

    @Test
    void migratesFiveTablesAndHasNoPendingWorkOnRepeat() throws SQLException {
        assertEquals(List.of("game_configurations", "graph_edges", "graph_nodes", "graph_problems",
                        "round_configurations"),
                strings("""
                        SELECT table_name FROM information_schema.tables
                        WHERE table_schema = current_schema() AND table_name <> 'flyway_schema_history'
                        ORDER BY table_name
                        """));
        assertEquals("1", flyway.info().current().getVersion().toString());
        assertEquals(0, flyway.info().pending().length);
        assertEquals(0, flyway.migrate().migrationsExecuted);
        assertTrue(flyway.validateWithResult().validationSuccessful);
        assertEquals(2, number("SELECT count(*) FROM graph_problems"));
    }

    @Test
    void generatesPositiveIdsAndDefaultsWhilePreservingTextAndSignedSeeds() throws SQLException {
        assertEquals(Long.MIN_VALUE, number("SELECT generation_seed FROM graph_problems WHERE id = 1"));
        assertEquals(Long.MAX_VALUE, number("SELECT generation_seed FROM graph_problems WHERE id = 2"));
        assertEquals(List.of(" v1 "), strings("SELECT generator_version FROM graph_problems WHERE id = 1"));
        assertEquals(List.of(" Title ", " Title "), strings("SELECT title FROM game_configurations ORDER BY id"));
        assertEquals(0, number("SELECT revision FROM game_configurations WHERE id = 1"));
        assertEquals(2, number("SELECT count(*) FROM game_configurations WHERE description IS NULL"));
        assertEquals(2, number("SELECT count(*) FROM graph_problems WHERE id > 0 AND created_at <= CURRENT_TIMESTAMP"));
        assertEquals(List.of("ALWAYS", "ALWAYS"), strings("""
                SELECT identity_generation FROM information_schema.columns
                WHERE table_schema = current_schema() AND is_identity = 'YES' ORDER BY table_name
                """));
        rejects("23514", "graph_problems_positive_id", """
                INSERT INTO graph_problems (id, owner_user_id, difficulty, generation_seed, generator_version, reference_max_flow)
                OVERRIDING SYSTEM VALUE VALUES (0, 42, 'EASY', 0, 'v1', 0)
                """);
        rejects("23514", "game_configurations_positive_id", """
                INSERT INTO game_configurations
                    (id, owner_user_id, title, difficulty, mode, penalties_enabled, spectating_enabled,
                     created_at, updated_at)
                OVERRIDING SYSTEM VALUE
                VALUES (-1, 42, 'Title', 'EASY', 'GUIDED', false, false, now(), now())
                """);
        rejects("428C9", null, "INSERT INTO graph_problems (id) VALUES (99)");
        rejects("428C9", null, "INSERT INTO game_configurations (id) VALUES (99)");
    }

    @ParameterizedTest
    @CsvSource({"EASY,GUIDED,false", "MEDIUM,GUIDED,false", "HARD,GUIDED,false",
            "EASY,CHALLENGE,false", "MEDIUM,CHALLENGE,false", "HARD,CHALLENGE,false",
            "EASY,CHALLENGE,true", "MEDIUM,CHALLENGE,true", "HARD,CHALLENGE,true"})
    void acceptsAllValidDifficultyModeAndPenaltyCombinations(String difficulty, String mode, boolean penalties)
            throws SQLException {
        try (var statement = connection.prepareStatement("""
                INSERT INTO graph_problems (owner_user_id, difficulty, generation_seed, generator_version, reference_max_flow)
                VALUES (42, ?, 0, 'v1', 1) RETURNING id
                """)) {
            statement.setString(1, difficulty);
            try (var result = statement.executeQuery()) {
                assertTrue(result.next());
                assertTrue(result.getLong(1) > 2);
            }
        }
        try (var statement = connection.prepareStatement("""
                INSERT INTO game_configurations
                    (owner_user_id, title, difficulty, mode, penalties_enabled, spectating_enabled,
                     created_at, updated_at)
                VALUES (9223372036854775807, 'Title', ?, ?, ?, false, now(), now()) RETURNING id
                """)) {
            statement.setString(1, difficulty);
            statement.setString(2, mode);
            statement.setBoolean(3, penalties);
            try (var result = statement.executeQuery()) {
                assertTrue(result.next());
                assertTrue(result.getLong(1) > 2);
            }
        }
    }

    static Stream<String[]> invalidChecks() {
        return Stream.of(
                new String[]{"graph_problems_positive_owner", "UPDATE graph_problems SET owner_user_id = 0"},
                new String[]{"graph_problems_positive_owner", "UPDATE graph_problems SET owner_user_id = -1"},
                new String[]{"graph_problems_difficulty", "UPDATE graph_problems SET difficulty = 'easy'"},
                new String[]{"graph_problems_generator_version", "UPDATE graph_problems SET generator_version = ''"},
                new String[]{"graph_problems_generator_version", "UPDATE graph_problems SET generator_version = '   '"},
                new String[]{"graph_problems_reference_max_flow", "UPDATE graph_problems SET reference_max_flow = -1"},
                new String[]{"graph_nodes_positive_key", "UPDATE graph_nodes SET node_key = 0 WHERE problem_id = 2 AND node_key = 3"},
                new String[]{"graph_nodes_positive_key", "UPDATE graph_nodes SET node_key = -1 WHERE problem_id = 2 AND node_key = 3"},
                new String[]{"graph_nodes_positive_order", "UPDATE graph_nodes SET node_order = 0"},
                new String[]{"graph_nodes_role", "UPDATE graph_nodes SET role = 'OTHER'"},
                new String[]{"graph_edges_positive_key", "UPDATE graph_edges SET edge_key = 0"},
                new String[]{"graph_edges_positive_key", "UPDATE graph_edges SET edge_key = -1"},
                new String[]{"graph_edges_positive_order", "UPDATE graph_edges SET edge_order = 0"},
                new String[]{"graph_edges_positive_capacity", "UPDATE graph_edges SET capacity = 0"},
                new String[]{"graph_edges_positive_capacity", "UPDATE graph_edges SET capacity = -1"},
                new String[]{"graph_edges_no_self_loop", "UPDATE graph_edges SET to_node_key = from_node_key"},
                new String[]{"game_configurations_positive_owner", "UPDATE game_configurations SET owner_user_id = 0"},
                new String[]{"game_configurations_positive_owner", "UPDATE game_configurations SET owner_user_id = -1"},
                new String[]{"game_configurations_title", "UPDATE game_configurations SET title = ''"},
                new String[]{"game_configurations_title", "UPDATE game_configurations SET title = '   '"},
                new String[]{"game_configurations_difficulty", "UPDATE game_configurations SET difficulty = 'OTHER'"},
                new String[]{"game_configurations_mode", "UPDATE game_configurations SET mode = 'OTHER'"},
                new String[]{"game_configurations_revision", "UPDATE game_configurations SET revision = -1"},
                new String[]{"game_configurations_timestamps", "UPDATE game_configurations SET updated_at = created_at - interval '1 second'"},
                new String[]{"game_configurations_penalties", "UPDATE game_configurations SET penalties_enabled = true WHERE id = 1"},
                new String[]{"round_configurations_number", "UPDATE round_configurations SET round_number = 0"},
                new String[]{"round_configurations_number", "UPDATE round_configurations SET round_number = 4"},
                new String[]{"round_configurations_time_limit", "UPDATE round_configurations SET time_limit_minutes = 0"},
                new String[]{"round_configurations_time_limit", "UPDATE round_configurations SET time_limit_minutes = -1"}
        );
    }

    @ParameterizedTest(name = "{0}: {1}")
    @MethodSource("invalidChecks")
    void rejectsCheckViolations(String constraint, String sql) {
        rejects("23514", constraint, sql);
    }

    @Test
    void requiresEveryColumnExceptDescription() throws SQLException {
        for (var table : List.of("graph_problems", "graph_nodes", "graph_edges", "game_configurations", "round_configurations")) {
            var columns = strings("SELECT column_name FROM information_schema.columns WHERE table_schema = current_schema()"
                    + " AND table_name = '" + table + "' ORDER BY ordinal_position");
            for (var column : columns) {
                if (column.equals("description")) {
                    continue;
                }
                var values = columns.stream().map(name -> name.equals(column) ? "NULL" : name).toList();
                rejects("23502", column, "INSERT INTO " + table + " (" + String.join(", ", columns)
                        + ") OVERRIDING SYSTEM VALUE SELECT " + String.join(", ", values) + " FROM " + table + " LIMIT 1");
            }
        }
    }

    @Test
    void rejectsDuplicateKeysOrdersTerminalsAndDirectedConnections() {
        rejects("23505", "graph_problems_pkey", """
                INSERT INTO graph_problems (id, owner_user_id, difficulty, generation_seed, generator_version, reference_max_flow)
                OVERRIDING SYSTEM VALUE VALUES (1, 42, 'EASY', 0, 'v1', 0)
                """);
        rejects("23505", "game_configurations_pkey", """
                INSERT INTO game_configurations OVERRIDING SYSTEM VALUE SELECT * FROM game_configurations WHERE id = 1
                """);
        rejects("23505", "graph_nodes_pkey", "INSERT INTO graph_nodes VALUES (1, 3, 4, 'INTERNAL')");
        rejects("23505", "graph_nodes_order_unique", "INSERT INTO graph_nodes VALUES (1, 4, 3, 'INTERNAL')");
        rejects("23505", "graph_nodes_terminal_unique", "INSERT INTO graph_nodes VALUES (1, 4, 4, 'SOURCE')");
        rejects("23505", "graph_nodes_terminal_unique", "INSERT INTO graph_nodes VALUES (1, 4, 4, 'SINK')");
        rejects("23505", "graph_edges_pkey", "INSERT INTO graph_edges VALUES (1, 1, 2, 2, 1, 1)");
        rejects("23505", "graph_edges_order_unique", "INSERT INTO graph_edges VALUES (1, 2, 1, 2, 1, 1)");
        rejects("23505", "graph_edges_connection_unique", "INSERT INTO graph_edges VALUES (1, 2, 2, 1, 2, 1)");
        rejects("23505", "round_configurations_pkey", "INSERT INTO round_configurations VALUES (1, 1, 2, 1)");
    }

    @Test
    void scopesEndpointsToTheirProblemAndRejectsMissingParents() throws SQLException {
        execute("INSERT INTO graph_nodes VALUES (2, 4, 4, 'INTERNAL')");
        rejects("23503", "graph_edges_from_node_fk", "INSERT INTO graph_edges VALUES (1, 2, 2, 4, 2, 1)");
        rejects("23503", "graph_edges_to_node_fk", "INSERT INTO graph_edges VALUES (1, 2, 2, 1, 4, 1)");
        rejects("23503", "graph_nodes_problem_fk", "INSERT INTO graph_nodes VALUES (99, 1, 1, 'SOURCE')");
        rejects("23503", "graph_edges_problem_fk", "INSERT INTO graph_edges VALUES (99, 1, 1, 1, 2, 1)");
        rejects("23503", "round_configurations_configuration_fk", "INSERT INTO round_configurations VALUES (99, 1, 1, 1)");
        rejects("23503", "round_configurations_problem_fk", "INSERT INTO round_configurations VALUES (1, 2, 99, 1)");
    }

    @Test
    void allowsOppositeEdgesRepeatedProblemsAndGraphScopedKeysAndOrders() throws SQLException {
        execute("INSERT INTO graph_nodes VALUES (1, 9223372036854775807, 2147483647, 'INTERNAL')");
        execute("INSERT INTO graph_edges VALUES (1, 9223372036854775807, 2147483647, 2, 1, 2147483647)");
        execute("INSERT INTO graph_edges VALUES (2, 1, 1, 1, 2, 1)");
        execute("INSERT INTO round_configurations VALUES (1, 2, 1, 2147483647), (1, 3, 1, 1), (2, 1, 1, 1)");
        execute("UPDATE game_configurations SET revision = 9223372036854775807, description = '  Description  '");
        assertEquals(List.of("  Description  ", "  Description  "),
                strings("SELECT description FROM game_configurations ORDER BY id"));
        assertEquals(3, number("SELECT count(*) FROM graph_edges"));
        assertEquals(4, number("SELECT count(*) FROM round_configurations WHERE problem_id = 1"));
    }

    @Test
    void cascadesOnlyConfigurationRoundsAndRestrictsGraphDeletion() throws SQLException {
        rejects("23001", "graph_nodes_problem_fk", "DELETE FROM graph_problems WHERE id = 2");
        rejects("23001", "graph_edges_from_node_fk", "DELETE FROM graph_nodes WHERE problem_id = 1 AND node_key = 1");
        rejects("23001", "graph_edges_to_node_fk", "DELETE FROM graph_nodes WHERE problem_id = 1 AND node_key = 2");
        execute("DELETE FROM graph_edges WHERE problem_id = 1");
        execute("DELETE FROM graph_nodes WHERE problem_id = 1");
        rejects("23001", "round_configurations_problem_fk", "DELETE FROM graph_problems WHERE id = 1");
        execute("DELETE FROM game_configurations WHERE id = 1");
        assertEquals(0, number("SELECT count(*) FROM round_configurations"));
        assertEquals(2, number("SELECT count(*) FROM graph_problems"));
        assertEquals(1, number("SELECT count(*) FROM game_configurations"));
        execute("DELETE FROM graph_problems WHERE id = 1");
        assertEquals(1, number("SELECT count(*) FROM graph_problems"));
        execute("INSERT INTO graph_edges VALUES (2, 1, 1, 1, 2, 1)");
        rejects("23001", null, "DELETE FROM graph_problems WHERE id = 2");
        assertEquals(1, number("SELECT count(*) FROM graph_edges WHERE problem_id = 2"));
        assertEquals(List.of("CASCADE", "RESTRICT", "RESTRICT", "RESTRICT", "RESTRICT", "RESTRICT"),
                strings("""
                        SELECT delete_rule FROM information_schema.referential_constraints
                        WHERE constraint_schema = current_schema() ORDER BY delete_rule
                        """));
    }

    @Test
    void providesSupportingIndexesAndLeavesCrossRowDomainRulesToTheAdapter() throws SQLException {
        assertEquals(List.of("game_configurations_owner_idx", "graph_edges_target_idx", "graph_problems_owner_idx",
                        "round_configurations_problem_idx"),
                strings("""
                        SELECT indexname FROM pg_indexes WHERE schemaname = current_schema()
                        AND indexname IN ('game_configurations_owner_idx', 'graph_edges_target_idx', 'graph_problems_owner_idx',
                                          'round_configurations_problem_idx') ORDER BY indexname
                        """));
        assertEquals(0, number("""
                SELECT count(*) FROM information_schema.triggers WHERE trigger_schema = current_schema()
                """));
        // SQL permits incomplete/mismatched aggregates; domain validation must complete them before saving.
        execute("INSERT INTO round_configurations VALUES (2, 3, 1, 1)");
        execute("UPDATE graph_problems SET reference_max_flow = 5 WHERE id = 1");
        assertEquals(1, number("SELECT count(*) FROM round_configurations WHERE configuration_id = 2"));
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private void execute(String sql) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private long number(String sql) throws SQLException {
        try (var statement = connection.createStatement(); var result = statement.executeQuery(sql)) {
            assertTrue(result.next());
            return result.getLong(1);
        }
    }

    private List<String> strings(String sql) throws SQLException {
        var values = new ArrayList<String>();
        try (var statement = connection.createStatement(); var result = statement.executeQuery(sql)) {
            while (result.next()) {
                values.add(result.getString(1));
            }
        }
        return values;
    }

    private void rejects(String state, String constraint, String sql) {
        var exception = assertThrows(SQLException.class, () -> execute(sql), sql);
        assertEquals(state, exception.getSQLState(), exception.getMessage());
        assertNotNull(exception.getMessage());
        if (constraint != null) {
            assertTrue(exception.getMessage().contains('"' + constraint + '"'), exception.getMessage());
        }
    }
}
