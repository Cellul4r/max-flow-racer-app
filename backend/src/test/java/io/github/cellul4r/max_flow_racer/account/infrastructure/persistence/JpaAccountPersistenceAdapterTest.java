package io.github.cellul4r.max_flow_racer.account.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.AccountDetails;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.NewAccount;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordLogin;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.AccountJpaRepository;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.EmailLinkJpaRepository;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.PasswordCredentialJpaRepository;

/**
 * Integration test against PostgreSQL. The class is not transactional, so every
 * adapter call runs and commits in its own transaction, as in production.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import(JpaAccountPersistenceAdapter.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JpaAccountPersistenceAdapterTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.6");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final Email ANN = Email.of("ann@school.com");
    private static final Email BEN = Email.of("ben@school.com");
    private static final PasswordHash HASH = new PasswordHash("$argon2id$v=19$m=19456,t=2,p=1$c2FsdA$Zmlyc3Q");
    private static final PasswordHash OTHER_HASH = new PasswordHash("$argon2id$v=19$m=19456,t=2,p=1$c2FsdA$c2Vjb25k");
    private static final Instant NOW = Instant.parse("2026-12-24T10:00:00Z");

    @Autowired
    private JpaAccountPersistenceAdapter adapter;

    @Autowired
    private AccountJpaRepository accounts;

    @Autowired
    private PasswordCredentialJpaRepository passwords;

    @Autowired
    private EmailLinkJpaRepository links;
    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @AfterEach
    void deleteAllRows() {
        jdbc.execute("TRUNCATE app_users, spring_session RESTART IDENTITY CASCADE");
    }

    @Test
    void savesTheAccountAndItsPasswordHash() {
        Account saved = adapter.createIfEmailFree(new NewAccount(ANN, HASH, NOW)).orElseThrow();

        assertEquals(new Account(saved.id(), ANN, NOW, false), saved);
        assertEquals(List.of(saved.id() + " ann@school.com"), jdbc.queryForList(
                "SELECT id || ' ' || email FROM app_users", String.class));
        assertEquals(List.of(saved.id() + " " + HASH.value()), jdbc.queryForList(
                "SELECT user_id || ' ' || password_hash FROM password_credentials", String.class));
    }

    /** The database refuses every password for a moment, as a failure between the two saves would. */
    @Test
    void savesNoAccountWhenItsPasswordCannotBeSaved() {
        jdbc.execute("ALTER TABLE password_credentials ADD CONSTRAINT refuse_all CHECK (false)");
        try {
            assertThrows(DataIntegrityViolationException.class,
                    () -> adapter.createIfEmailFree(new NewAccount(ANN, HASH, NOW)));
        } finally {
            jdbc.execute("ALTER TABLE password_credentials DROP CONSTRAINT refuse_all");
        }

        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM app_users", Long.class));
    }

    @Test
    void aTakenEmailSavesNothingAndKeepsTheFirstPassword() {
        adapter.createIfEmailFree(new NewAccount(ANN, HASH, NOW));

        Optional<Account> second = adapter.createIfEmailFree(new NewAccount(ANN, OTHER_HASH, NOW));

        assertEquals(Optional.empty(), second);
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM app_users", Long.class));
        assertEquals(List.of(HASH.value()),
                jdbc.queryForList("SELECT password_hash FROM password_credentials", String.class));
    }

    /** The second one can't see the first account yet, so only the database can tell that the email is taken. */
    @Test
    void ofTwoRegistrationsAtTheSameMomentOnlyTheFirstIsSaved() throws Exception {
        var firstSaved = new CountDownLatch(1);
        var commitFirst = new CountDownLatch(1);
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = threads.submit(() -> new TransactionTemplate(transactionManager)
                    .executeWithoutResult(status -> {
                        adapter.createIfEmailFree(new NewAccount(ANN, HASH, NOW));
                        firstSaved.countDown();
                        awaitQuietly(commitFirst);
                    }));
            assertTrue(firstSaved.await(10, TimeUnit.SECONDS));

            Future<Optional<Account>> second = threads.submit(
                    () -> adapter.createIfEmailFree(new NewAccount(ANN, OTHER_HASH, NOW)));

            assertThrows(TimeoutException.class, () -> second.get(300, TimeUnit.MILLISECONDS),
                    "it must wait until the first registration has committed");
            commitFirst.countDown();
            first.get(10, TimeUnit.SECONDS);
            assertEquals(Optional.empty(), second.get(10, TimeUnit.SECONDS));
        } finally {
            commitFirst.countDown();
            threads.shutdownNow();
        }
        assertEquals(List.of(HASH.value()),
                jdbc.queryForList("SELECT password_hash FROM password_credentials", String.class));
    }

    @Test
    void findsTheAccountAndThePasswordHashOfAnEmail() {
        adapter.createIfEmailFree(new NewAccount(BEN, OTHER_HASH, NOW));
        Account ann = adapter.createIfEmailFree(new NewAccount(ANN, HASH, NOW)).orElseThrow();

        assertEquals(Optional.of(new PasswordLogin(ann, HASH)), adapter.findByEmail(ANN));
        assertEquals(Optional.empty(), adapter.findByEmail(Email.of("nobody@school.com")));
    }

    /** The accounts kept for the hosts from before HOST-AUTH have none, and later the ones that use Google. */
    @Test
    void anAccountWithoutAPasswordIsNotFound() {
        jdbc.update("INSERT INTO app_users (email, created_at) VALUES ('ann@school.com', now())");

        assertEquals(Optional.empty(), adapter.findByEmail(ANN));
    }

    /** Also one without a password: a login only knows the account's ID. */
    @Test
    void findsAnAccountByItsId() {
        jdbc.update("INSERT INTO app_users (email, created_at) VALUES ('ben@school.com', now())");
        Account ann = adapter.createIfEmailFree(new NewAccount(ANN, HASH, NOW)).orElseThrow();

        assertEquals(Optional.of(ann), adapter.findById(ann.id()));
        assertEquals(BEN, adapter.findById(ann.id() - 1).orElseThrow().email());
        assertEquals(Optional.empty(), adapter.findById(ann.id() + 1));
    }

    /** So a page offers someone who came with Google to choose a password, not to change it. */
    @Test
    void theDetailsSayWhetherThereIsAPassword() {
        jdbc.update("INSERT INTO app_users (email, created_at) VALUES ('ben@school.com', now())");
        Account ann = adapter.createIfEmailFree(new NewAccount(ANN, HASH, NOW)).orElseThrow();
        Account ben = adapter.findAccountByEmail(BEN).orElseThrow();

        assertEquals(Optional.of(new AccountDetails(ann, true)), adapter.findDetails(ann.id()));
        assertEquals(Optional.of(new AccountDetails(ben, false)), adapter.findDetails(ben.id()));
        assertEquals(Optional.empty(), adapter.findDetails(ann.id() + 1));
    }

    @Test
    void findsThePasswordHashOfAnAccount() {
        jdbc.update("INSERT INTO app_users (email, created_at) VALUES ('ben@school.com', now())");
        Account ann = adapter.createIfEmailFree(new NewAccount(ANN, HASH, NOW)).orElseThrow();

        assertEquals(Optional.of(new PasswordLogin(ann, HASH)), adapter.findByAccountId(ann.id()));
        assertEquals(Optional.empty(), adapter.findByAccountId(ann.id() - 1), "Ben has no password");
        assertEquals(Optional.empty(), adapter.findByAccountId(ann.id() + 1), "nobody has this ID");
    }

    @Test
    void changingAPasswordEndsEveryLoginOfThisAccountOnly() {
        Account ann = adapter.createIfEmailFree(new NewAccount(ANN, HASH, NOW)).orElseThrow();
        Account ben = adapter.createIfEmailFree(new NewAccount(BEN, HASH, NOW)).orElseThrow();
        saveLogin("ann's laptop", ann);
        saveLogin("ann's phone", ann);
        saveLogin("ben's laptop", ben);

        assertTrue(adapter.changeAndEndLogins(ann.id(), HASH, OTHER_HASH));

        assertEquals(OTHER_HASH, adapter.findByEmail(ANN).orElseThrow().passwordHash());
        assertEquals(HASH, adapter.findByEmail(BEN).orElseThrow().passwordHash());
        assertEquals(List.of("ben's laptop"), savedLogins());
    }

    @Test
    void aPasswordThatWasChangedInTheMeantimeStaysAndSoDoTheLogins() {
        Account ann = adapter.createIfEmailFree(new NewAccount(ANN, OTHER_HASH, NOW)).orElseThrow();
        saveLogin("ann's laptop", ann);

        assertFalse(adapter.changeAndEndLogins(ann.id(), HASH, new PasswordHash("$argon2id$v=19$c2FsdA$dGhpcmQ")));

        assertEquals(OTHER_HASH, adapter.findByEmail(ANN).orElseThrow().passwordHash());
        assertEquals(List.of("ann's laptop"), savedLogins());
    }

    /** Otherwise the old logins would go on after a change. The database keeps this one, as a failure would. */
    @Test
    void whenTheLoginsCannotBeEndedThePasswordStaysToo() {
        Account ann = adapter.createIfEmailFree(new NewAccount(ANN, HASH, NOW)).orElseThrow();
        saveLogin("ann's laptop", ann);
        jdbc.execute("CREATE TABLE keeps_logins AS SELECT primary_id FROM spring_session");
        jdbc.execute("ALTER TABLE keeps_logins ADD FOREIGN KEY (primary_id) REFERENCES spring_session");
        try {
            assertThrows(DataIntegrityViolationException.class,
                    () -> adapter.changeAndEndLogins(ann.id(), HASH, OTHER_HASH));
        } finally {
            jdbc.execute("DROP TABLE keeps_logins");
        }

        assertEquals(HASH, adapter.findByEmail(ANN).orElseThrow().passwordHash());
        assertEquals(List.of("ann's laptop"), savedLogins());
    }

    @Test
    void needsAllRepositories() {
        assertThrows(IllegalArgumentException.class, () -> new JpaAccountPersistenceAdapter(null, passwords, links));
        assertThrows(IllegalArgumentException.class, () -> new JpaAccountPersistenceAdapter(accounts, null, links));
        assertThrows(IllegalArgumentException.class,
                () -> new JpaAccountPersistenceAdapter(accounts, passwords, null));
    }

    /** A login as Spring Session saves it: under the account's ID. */
    private void saveLogin(String name, Account account) {
        jdbc.update("""
                INSERT INTO spring_session (primary_id, session_id, creation_time, last_access_time,
                    max_inactive_interval, expiry_time, principal_name)
                VALUES (?, ?, 0, 0, 1800, 1800000, ?)
                """, name, name, Long.toString(account.id()));
    }

    private List<String> savedLogins() {
        return jdbc.queryForList("SELECT trim(session_id) FROM spring_session", String.class);
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
