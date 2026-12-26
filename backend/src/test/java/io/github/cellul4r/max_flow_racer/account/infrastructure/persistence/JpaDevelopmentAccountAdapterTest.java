package io.github.cellul4r.max_flow_racer.account.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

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

/** The hosts of a development backend, in a database where nobody has registered yet. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import(JpaDevelopmentAccountAdapter.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JpaDevelopmentAccountAdapterTest {
    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.6");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private JpaDevelopmentAccountAdapter adapter;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void startWithoutAccounts() {
        jdbc.execute("TRUNCATE app_users RESTART IDENTITY CASCADE");
    }

    @Test
    void host1GetsAnAccountWithoutAPassword() {
        adapter.createIfMissing(1);

        assertEquals(List.of("1 owner-1@dev.invalid"), saved());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM password_credentials", Integer.class));
    }

    /** Otherwise the first person to register would get host 1's number, or an error. */
    @Test
    void whoeverRegistersNextGetsAHigherNumber() {
        adapter.createIfMissing(1);
        assertEquals(2, register("ann@school.com"));

        adapter.createIfMissing(990_001);
        assertEquals(990_002, register("ben@school.com"));

        adapter.createIfMissing(5);
        assertEquals(990_003, register("cleo@school.com"));
    }

    @Test
    void anAccountThatExistsStaysAsItIs() {
        long ann = register("ann@school.com");

        adapter.createIfMissing(ann);
        adapter.createIfMissing(ann);

        assertEquals(List.of(ann + " ann@school.com"), saved());
        assertEquals(ann + 1, register("ben@school.com"));
    }

    @Test
    void refusesAMissingRepository() {
        assertThrows(IllegalArgumentException.class, () -> new JpaDevelopmentAccountAdapter(null));
    }

    private long register(String email) {
        return jdbc.queryForObject("""
                INSERT INTO app_users (email, created_at) VALUES (?, CURRENT_TIMESTAMP) RETURNING id
                """, Long.class, email);
    }

    private List<String> saved() {
        return jdbc.queryForList("SELECT id || ' ' || email FROM app_users ORDER BY id", String.class);
    }
}
