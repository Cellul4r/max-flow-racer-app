package io.github.cellul4r.max_flow_racer.account.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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
import io.github.cellul4r.max_flow_racer.account.domain.AddedGoogleLogin;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.GoogleIdentity;
import io.github.cellul4r.max_flow_racer.account.domain.LinkPurpose;
import io.github.cellul4r.max_flow_racer.account.domain.LinkToken;
import io.github.cellul4r.max_flow_racer.account.domain.LinkTokenDigest;
import io.github.cellul4r.max_flow_racer.account.domain.NewAccount;
import io.github.cellul4r.max_flow_racer.account.domain.NewEmailLink;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;

/**
 * Google logins against PostgreSQL. The class is not transactional, so every
 * adapter call commits on its own, as in production.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import({JpaGoogleLoginAdapter.class, JpaEmailLinkAdapter.class, JpaAccountPersistenceAdapter.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JpaGoogleLoginAdapterTest {
    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.6");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final Instant TEN = Instant.parse("2026-12-26T10:00:00Z");
    private static final Instant ELEVEN = TEN.plus(Duration.ofHours(1));
    private static final PasswordHash HASH = new PasswordHash("$test$blue-river7");
    private static final GoogleIdentity KIM = person("kim-1", "kim@school.com");
    private static final GoogleIdentity ANN_AT_GOOGLE = person("ann-1", "ann@school.com");

    @Autowired
    private JpaGoogleLoginAdapter logins;
    @Autowired
    private JpaEmailLinkAdapter links;
    @Autowired
    private JpaAccountPersistenceAdapter accounts;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private PlatformTransactionManager transactions;

    private final ExecutorService threads = Executors.newFixedThreadPool(8);
    private Account ann;
    private Account ben;

    @BeforeEach
    void registerAnnAndBen() {
        ann = register("ann@school.com");
        ben = register("ben@school.com");
    }

    @AfterEach
    void deleteAllRows() {
        threads.shutdownNow();
        jdbc.execute("TRUNCATE app_users, spring_session RESTART IDENTITY CASCADE");
    }

    @Test
    void aNewPersonGetsAnAccountWithAConfirmedEmailAndNoPassword() {
        Account kim = logins.createIfEmailFree(KIM, ELEVEN).orElseThrow();

        assertEquals(new Account(kim.id(), Email.of("kim@school.com"), ELEVEN, true), kim);
        assertEquals(Optional.of(kim), accounts.findById(kim.id()));
        assertEquals(Optional.of(kim), logins.findByGoogleId("kim-1"));
        assertEquals(Optional.empty(), accounts.findByAccountId(kim.id()));
    }

    @Test
    void anUnknownPersonHasNoAccount() {
        logins.createIfEmailFree(KIM, TEN);

        assertEquals(Optional.empty(), logins.findByGoogleId("kim@school.com"));
        assertEquals(Optional.empty(), logins.findByGoogleId("KIM-1"));
    }

    @Test
    void aTakenEmailMakesNoAccount() {
        assertEquals(Optional.empty(), logins.createIfEmailFree(ANN_AT_GOOGLE, TEN));

        assertEquals(Optional.empty(), logins.findByGoogleId("ann-1"));
        assertEquals(2, count("app_users"));
    }

    @Test
    void whenAPersonComesManyTimesAtTheSameMomentThereIsOneAccount() throws Exception {
        Callable<Boolean> create = () -> logins.createIfEmailFree(KIM, TEN).isPresent();
        Callable<Boolean> add = () -> logins.addToAccount(ANN_AT_GOOGLE, TEN).isPresent();

        assertEquals(1, howManyWorked(threads.invokeAll(Collections.nCopies(8, create))));
        assertEquals(1, howManyWorked(threads.invokeAll(Collections.nCopies(8, add))));

        assertEquals(3, count("app_users"));
        assertEquals(2, count("google_logins"));
    }

    @Test
    void aConfirmedAccountKeepsItsPasswordItsLoginsAndItsLinks() {
        confirm(ann);
        LinkTokenDigest link = passwordLink(ann);
        saveLogin("ann's laptop", ann);

        AddedGoogleLogin added = logins.addToAccount(ANN_AT_GOOGLE, ELEVEN).orElseThrow();

        assertEquals(new AddedGoogleLogin(new Account(ann.id(), ann.email(), TEN, true), false), added);
        assertEquals(Optional.of(added.account()), logins.findByGoogleId("ann-1"));
        assertEquals(HASH, accounts.findByAccountId(ann.id()).orElseThrow().passwordHash());
        assertEquals(List.of("ann's laptop"), savedLogins());
        assertTrue(links.canChoosePassword(link, ELEVEN.minusSeconds(1)));
    }

    /** Whoever registered with the address before its owner came must not keep a way in. */
    @Test
    void anUnconfirmedAccountLosesItsPasswordItsLoginsAndItsLinks() {
        LinkTokenDigest link = passwordLink(ann);
        LinkTokenDigest bensLink = passwordLink(ben);
        saveLogin("a stranger's laptop", ann);
        saveLogin("ben's laptop", ben);

        AddedGoogleLogin added = logins.addToAccount(ANN_AT_GOOGLE, ELEVEN).orElseThrow();

        assertEquals(new AddedGoogleLogin(new Account(ann.id(), ann.email(), TEN, true), true), added);
        assertEquals(Optional.of(added.account()), logins.findByGoogleId("ann-1"));
        assertEquals(Optional.empty(), accounts.findByAccountId(ann.id()));
        assertEquals(List.of("ben's laptop"), savedLogins());
        assertFalse(links.canChoosePassword(link, TEN));
        assertTrue(links.canChoosePassword(bensLink, TEN));
        assertEquals(HASH, accounts.findByAccountId(ben.id()).orElseThrow().passwordHash());
    }

    @Test
    void anAccountHasOnlyOneGoogleLogin() {
        Account kim = logins.createIfEmailFree(KIM, TEN).orElseThrow();

        assertEquals(Optional.empty(), logins.addToAccount(person("new-1", "kim@school.com"), ELEVEN));

        assertEquals(Optional.empty(), logins.findByGoogleId("new-1"));
        assertEquals(Optional.of(kim), logins.findByGoogleId("kim-1"));
    }

    @Test
    void anUnknownEmailHasNoAccountToAddTo() {
        assertEquals(Optional.empty(), logins.addToAccount(KIM, TEN));

        assertEquals(0, count("google_logins"));
    }

    /** Otherwise a stranger's password would be gone while their login goes on. */
    @Test
    void whenTheLoginsCannotBeEndedEverythingStays() {
        saveLogin("a stranger's laptop", ann);
        jdbc.execute("CREATE TABLE keeps_logins AS SELECT primary_id FROM spring_session");
        jdbc.execute("ALTER TABLE keeps_logins ADD FOREIGN KEY (primary_id) REFERENCES spring_session");
        try {
            assertThrows(DataIntegrityViolationException.class, () -> logins.addToAccount(ANN_AT_GOOGLE, ELEVEN));
        } finally {
            jdbc.execute("DROP TABLE keeps_logins");
        }

        assertEquals(HASH, accounts.findByAccountId(ann.id()).orElseThrow().passwordHash());
        assertEquals(Optional.of(ann), accounts.findById(ann.id()));
        assertEquals(Optional.empty(), logins.findByGoogleId("ann-1"));
    }

    /** Its owner had only mistyped the address, and corrects it at the last moment: it was never Ann's account. */
    @Test
    void anAccountWhoseEmailIsBeingCorrectedIsLeftAlone() throws Exception {
        var corrected = new CountDownLatch(1);
        var commit = new CountDownLatch(1);
        Future<?> correction = threads.submit(() -> new TransactionTemplate(transactions)
                .executeWithoutResult(status -> {
                    jdbc.update("UPDATE app_users SET email = 'tom@school.com' WHERE id = ?", ann.id());
                    corrected.countDown();
                    awaitQuietly(commit);
                }));
        assertTrue(corrected.await(10, TimeUnit.SECONDS));

        Future<Optional<AddedGoogleLogin>> added = threads.submit(() -> logins.addToAccount(ANN_AT_GOOGLE, ELEVEN));
        assertThrows(TimeoutException.class, () -> added.get(300, TimeUnit.MILLISECONDS));
        commit.countDown();
        correction.get(10, TimeUnit.SECONDS);

        assertEquals(Optional.empty(), added.get(10, TimeUnit.SECONDS));
        assertEquals(HASH, accounts.findByAccountId(ann.id()).orElseThrow().passwordHash());
    }

    @Test
    void deletingAnAccountDeletesItsGoogleLogin() {
        Account kim = logins.createIfEmailFree(KIM, TEN).orElseThrow();

        jdbc.update("DELETE FROM app_users WHERE id = ?", kim.id());

        assertEquals(0, count("google_logins"));
    }

    private Account register(String email) {
        return accounts.createIfEmailFree(new NewAccount(Email.of(email), HASH, TEN)).orElseThrow();
    }

    private static GoogleIdentity person(String googleId, String email) {
        return new GoogleIdentity(googleId, Email.of(email), true, true);
    }

    private static int howManyWorked(List<Future<Boolean>> answers) throws Exception {
        int worked = 0;
        for (Future<Boolean> answer : answers) {
            worked += answer.get() ? 1 : 0;
        }
        return worked;
    }

    private void confirm(Account account) {
        jdbc.update("UPDATE app_users SET email_confirmed_at = created_at WHERE id = ?", account.id());
    }

    private LinkTokenDigest passwordLink(Account account) {
        LinkTokenDigest digest = LinkToken.random(new SecureRandom()).digest();
        assertTrue(links.createIfAllowed(
                new NewEmailLink(account.id(), account.email(), LinkPurpose.NEW_PASSWORD, digest, TEN)));
        return digest;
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

    private int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
