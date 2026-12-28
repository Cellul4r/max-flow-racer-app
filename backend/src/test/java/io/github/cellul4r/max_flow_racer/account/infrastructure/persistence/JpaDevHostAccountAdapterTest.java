package io.github.cellul4r.max_flow_racer.account.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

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

import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;

/** Gives account 1 a real confirmed email and password in development when .env.dev sets them. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import(JpaDevHostAccountAdapter.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JpaDevHostAccountAdapterTest {
    private static final Instant NOW = Instant.parse("2026-12-27T09:00:00Z");

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.6");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private JpaDevHostAccountAdapter adapter;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void startWithoutAccounts() {
        jdbc.execute("TRUNCATE app_users RESTART IDENTITY CASCADE");
    }

    @Test
    void createsConfirmedHostOneFromScratchAndNextAccountGetsTwo() {
        adapter.upsertHostOne(Email.of("host@school.com"), new PasswordHash("$argon2id$hash-1"), NOW);

        assertEquals(List.of("1 host@school.com"), saved());
        assertEquals("$argon2id$hash-1", passwordHashOf(1));
        assertTrue(isConfirmed(1));
        assertEquals(2, register("ann@school.com"));
    }

    @Test
    void updatesExistingPlaceholderHostOneWithoutChangingItsId() {
        jdbc.update("""
                INSERT INTO app_users (id, email, created_at) OVERRIDING SYSTEM VALUE
                VALUES (1, 'owner-1@dev.invalid', ?)
                """, Timestamp.from(NOW));

        adapter.upsertHostOne(Email.of("host@school.com"), new PasswordHash("$argon2id$hash-1"), NOW);
        adapter.upsertHostOne(Email.of("new-host@school.com"), new PasswordHash("$argon2id$hash-2"), NOW);

        assertEquals(List.of("1 new-host@school.com"), saved());
        assertEquals("$argon2id$hash-2", passwordHashOf(1));
        assertTrue(isConfirmed(1));
    }

    @Test
    void refusesEmailAlreadyOwnedByAnotherAccount() {
        adapter.upsertHostOne(Email.of("host@school.com"), new PasswordHash("$argon2id$hash-1"), NOW);
        register("ann@school.com");

        assertThrows(IllegalStateException.class,
                () -> adapter.upsertHostOne(Email.of("ann@school.com"), new PasswordHash("$argon2id$hash-2"), NOW));
    }

    @Test
    void refusesMissingRepositories() {
        assertThrows(IllegalArgumentException.class, () -> new JpaDevHostAccountAdapter(null, null));
    }

    private long register(String email) {
        return jdbc.queryForObject("""
                INSERT INTO app_users (email, created_at) VALUES (?, CURRENT_TIMESTAMP) RETURNING id
                """, Long.class, email);
    }

    private List<String> saved() {
        return jdbc.queryForList("SELECT id || ' ' || email FROM app_users ORDER BY id", String.class);
    }

    private String passwordHashOf(long id) {
        return jdbc.queryForObject("SELECT password_hash FROM password_credentials WHERE user_id = ?",
                String.class, id);
    }

    private boolean isConfirmed(long id) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT email_confirmed_at IS NOT NULL FROM app_users WHERE id = ?", Boolean.class, id));
    }
}
