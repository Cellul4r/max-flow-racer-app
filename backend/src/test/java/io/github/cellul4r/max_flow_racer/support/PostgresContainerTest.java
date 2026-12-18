package io.github.cellul4r.max_flow_racer.support;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Base class for full application-context tests. The application always runs
 * with a database, so these tests point the datasource at a PostgreSQL
 * container. Requires a running Docker daemon.
 *
 * <p>One container serves the whole test run (the Testcontainers singleton
 * pattern): it starts once and is removed when the JVM exits. Spring caches
 * application contexts and reuses one for every test class with the same
 * setup, so a container stopped after each class would leave a cached
 * context pointing at a dead port. Subclasses keep their data apart with
 * their own owner IDs instead of a fresh database.
 */
public abstract class PostgresContainerTest {

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.6");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        // No background deadline job: a tick could end or change rounds while a test reads them.
        // Tests that need it call CloseDueRoundsUseCase themselves.
        registry.add("max-flow-racer.round-timer.enabled", () -> "false");
    }
}
