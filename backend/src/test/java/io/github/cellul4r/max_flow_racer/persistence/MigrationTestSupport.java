package io.github.cellul4r.max_flow_racer.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Runs the Flyway migrations into a fresh, isolated schema per test and offers
 * plain JDBC helpers, so migration tests check the SQL itself without JPA.
 * Requires a running Docker daemon.
 */
@Testcontainers
abstract class MigrationTestSupport {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.6");

    protected Flyway flyway;
    protected Connection connection;
    private String schema;

    /**
     * Migrates a new schema up to {@code target} (a version such as "1", or
     * "latest") and connects to it; returns how many migrations ran.
     */
    protected int migrateIsolatedSchema(String target) throws SQLException {
        schema = "migration_" + UUID.randomUUID().toString().replace("-", "");
        flyway = Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .schemas(schema)
                .defaultSchema(schema)
                .locations("classpath:db/migration")
                .target(target)
                .load();
        int executed = flyway.migrate().migrationsExecuted;
        connection = connect();
        connection.setSchema(schema);
        return executed;
    }

    /**
     * Migrates the same schema on to {@code target}, as a later release would
     * after rows were saved; returns how many migrations ran.
     */
    protected int migrateFurther(String target) {
        flyway = Flyway.configure()
                .configuration(flyway.getConfiguration())
                .target(target)
                .load();
        return flyway.migrate().migrationsExecuted;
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

    protected void execute(String sql) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    protected long number(String sql) throws SQLException {
        try (var statement = connection.createStatement(); var result = statement.executeQuery(sql)) {
            assertTrue(result.next());
            return result.getLong(1);
        }
    }

    protected List<String> strings(String sql) throws SQLException {
        var values = new ArrayList<String>();
        try (var statement = connection.createStatement(); var result = statement.executeQuery(sql)) {
            while (result.next()) {
                values.add(result.getString(1));
            }
        }
        return values;
    }

    /** The table's column names in their order. */
    protected List<String> columns(String table) throws SQLException {
        return strings("""
                SELECT column_name FROM information_schema.columns
                WHERE table_schema = current_schema() AND table_name = '%s'
                ORDER BY ordinal_position
                """.formatted(table));
    }

    /** Asserts that {@code sql} fails with the SQL state and, when given, names the constraint. */
    protected void rejects(String state, String constraint, String sql) {
        var exception = assertThrows(SQLException.class, () -> execute(sql), sql);
        assertEquals(state, exception.getSQLState(), exception.getMessage());
        assertNotNull(exception.getMessage());
        if (constraint != null) {
            assertTrue(exception.getMessage().contains('"' + constraint + '"'), exception.getMessage());
        }
    }

    /** Runs {@code statements} in one transaction and commits them. */
    protected void commitTogether(String... statements) throws SQLException {
        connection.setAutoCommit(false);
        try {
            for (String sql : statements) {
                execute(sql);
            }
            connection.commit();
        } finally {
            connection.setAutoCommit(true);
        }
    }

    /**
     * Asserts that {@code statements} each succeed in one transaction but the
     * commit fails, as a deferred key does, with the SQL state and constraint.
     */
    protected void rejectsAtCommit(String state, String constraint, String... statements) throws SQLException {
        connection.setAutoCommit(false);
        try {
            for (String sql : statements) {
                execute(sql);
            }
            var exception = assertThrows(SQLException.class, connection::commit);
            assertEquals(state, exception.getSQLState(), exception.getMessage());
            assertTrue(exception.getMessage().contains('"' + constraint + '"'), exception.getMessage());
        } finally {
            connection.rollback();
            connection.setAutoCommit(true);
        }
    }

    private static Connection connect() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }
}
