package io.github.cellul4r.max_flow_racer.account.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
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
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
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
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.EmailCorrection;
import io.github.cellul4r.max_flow_racer.account.domain.LinkPurpose;
import io.github.cellul4r.max_flow_racer.account.domain.LinkToken;
import io.github.cellul4r.max_flow_racer.account.domain.LinkTokenDigest;
import io.github.cellul4r.max_flow_racer.account.domain.NewAccount;
import io.github.cellul4r.max_flow_racer.account.domain.NewEmailLink;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;

/**
 * The links in emails against PostgreSQL. The class is not transactional, so
 * every adapter call commits on its own, as in production.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import({JpaEmailLinkAdapter.class, JpaAccountPersistenceAdapter.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@ExtendWith(OutputCaptureExtension.class)
class JpaEmailLinkAdapterTest {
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
    private static final PasswordHash OLD = new PasswordHash("$test$blue-river7");
    private static final PasswordHash NEW = new PasswordHash("$test$green-lake8");
    private static final Instant TEN = Instant.parse("2026-12-26T10:00:00Z");
    private static final LinkPurpose PASSWORD = LinkPurpose.NEW_PASSWORD;
    private static final LinkPurpose CONFIRM = LinkPurpose.CONFIRM_EMAIL;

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
        ann = accounts.createIfEmailFree(new NewAccount(ANN, OLD, TEN)).orElseThrow();
        ben = accounts.createIfEmailFree(new NewAccount(BEN, OLD, TEN)).orElseThrow();
    }

    @AfterEach
    void deleteAllRows() {
        threads.shutdownNow();
        jdbc.execute("TRUNCATE app_users, spring_session RESTART IDENTITY CASCADE");
    }

    @Test
    void onlyTheDigestOfALinkIsSaved() {
        LinkToken token = LinkToken.random(new SecureRandom());

        assertTrue(links.createIfAllowed(new NewEmailLink(ann.id(), ANN, PASSWORD, token.digest(), TEN)));

        String row = jdbc.queryForObject("SELECT CAST(email_links AS text) FROM email_links", String.class);
        assertTrue(row.contains(token.digest().value()), row);
        assertFalse(row.contains(token.value()), row);
    }

    @Test
    void aPasswordLinkWorksOnceAndOnlyForOneHour() {
        LinkTokenDigest link = linkFor(ann, PASSWORD, TEN);
        assertTrue(links.canChoosePassword(link, after(59)));
        assertFalse(links.canChoosePassword(link, after(60)));
        assertEquals(Optional.empty(), links.choosePassword(link, NEW, after(60)));

        assertTrue(links.choosePassword(link, NEW, after(59)).isPresent());

        assertFalse(links.canChoosePassword(link, after(59)));
        assertEquals(Optional.empty(), links.choosePassword(link, OLD, after(59)));
        assertEquals(NEW, hashOf(ann));
    }

    /** Whoever had the old password is out, and the link was sent to the address, so it is the owner's. */
    @Test
    void aNewPasswordEndsEveryLoginAndLinkOfThisAccountAndConfirmsItsEmail() {
        LinkTokenDigest confirm = linkFor(ann, CONFIRM, TEN);
        LinkTokenDigest bensLink = linkFor(ben, PASSWORD, TEN);
        saveLogin("ann's laptop", ann);
        saveLogin("ben's laptop", ben);

        Account changed = links.choosePassword(linkFor(ann, PASSWORD, TEN), NEW, after(1)).orElseThrow();

        assertEquals(new Account(ann.id(), ANN, TEN, true), changed);
        assertEquals(Optional.of(changed), accounts.findById(ann.id()));
        assertEquals(List.of("ben's laptop"),
                jdbc.queryForList("SELECT trim(session_id) FROM spring_session", String.class));
        assertFalse(links.confirmEmail(confirm, after(1)));
        assertTrue(links.canChoosePassword(bensLink, after(1)));
        assertEquals(OLD, hashOf(ben));
        assertFalse(isConfirmed(ben));
    }

    /** A person who asks twice opens the newest email, and the older link must not lie around. */
    @Test
    void aNewerLinkReplacesTheOlderOneOfTheSamePurposeOnly() {
        LinkTokenDigest older = linkFor(ann, PASSWORD, TEN);
        LinkTokenDigest confirm = linkFor(ann, CONFIRM, TEN);
        LinkTokenDigest bensLink = linkFor(ben, PASSWORD, TEN);

        LinkTokenDigest newer = linkFor(ann, PASSWORD, after(1));

        assertFalse(links.canChoosePassword(older, after(2)));
        assertTrue(links.canChoosePassword(newer, after(2)));
        assertTrue(links.canChoosePassword(bensLink, after(2)));
        assertTrue(links.confirmEmail(confirm, after(2)));
    }

    @Test
    void theFourthLinkWithinAnHourIsRefusedAndTheThirdGoesOnWorking() {
        linkFor(ann, PASSWORD, TEN);
        linkFor(ann, PASSWORD, after(10));
        LinkTokenDigest third = linkFor(ann, PASSWORD, after(20));

        assertFalse(links.createIfAllowed(newLink(ann, PASSWORD, after(59))));

        assertTrue(links.canChoosePassword(third, after(59)));
        assertTrue(links.createIfAllowed(newLink(ann, CONFIRM, after(59))), "each purpose counts for itself");
        assertTrue(links.createIfAllowed(newLink(ben, PASSWORD, after(59))), "each account counts for itself");
        assertTrue(links.createIfAllowed(newLink(ann, PASSWORD, after(60))), "the first one is an hour ago");
    }

    /** Using a link up must not give someone a new one to flood the inbox with. */
    @Test
    void aUsedLinkStillCounts() {
        for (int i = 0; i < 3; i++) {
            assertTrue(links.choosePassword(linkFor(ann, PASSWORD, after(i)), NEW, after(i)).isPresent());
        }

        assertFalse(links.createIfAllowed(newLink(ann, PASSWORD, after(4))));
    }

    @Test
    void oldRowsDoNotPileUp() {
        for (int day = 0; day < 10; day++) {
            linkFor(ann, PASSWORD, after(day * 24 * 60));
        }

        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM email_links", Integer.class));
    }

    @Test
    void whenManyAskAtTheSameMomentThereAreThreeLinksAndOneWorks() throws Exception {
        List<Future<Boolean>> asked = threads.invokeAll(
                Collections.nCopies(8, () -> links.createIfAllowed(newLink(ann, PASSWORD, TEN))));

        int allowed = 0;
        for (Future<Boolean> answer : asked) {
            allowed += answer.get() ? 1 : 0;
        }
        assertEquals(3, allowed);
        assertEquals(3, jdbc.queryForObject("SELECT count(*) FROM email_links", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM email_links WHERE NOT ended", Integer.class));
    }

    @Test
    void whenALinkIsUsedTwiceAtTheSameMomentOnlyOneCounts() throws Exception {
        LinkTokenDigest link = linkFor(ann, PASSWORD, TEN);

        List<Future<Boolean>> used = threads.invokeAll(Collections.nCopies(8,
                () -> links.choosePassword(link, NEW, after(1)).isPresent()));

        int worked = 0;
        for (Future<Boolean> answer : used) {
            worked += answer.get() ? 1 : 0;
        }
        assertEquals(1, worked);
    }

    /** The email was corrected while the request was on its way: the link would go to a stranger. */
    @Test
    void noLinkIsMadeForAnEmailThatTheAccountNoLongerHas() {
        var toTheOldAddress = new NewEmailLink(ann.id(), Email.of("ann@scool.com"), PASSWORD, digest(), TEN);

        assertFalse(links.createIfAllowed(toTheOldAddress));
        assertFalse(links.createIfAllowed(new NewEmailLink(ben.id() + 1, ANN, PASSWORD, digest(), TEN)));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM email_links", Integer.class));
    }

    @Test
    void openingTheLinkConfirmsTheEmailAlsoTheSecondTime() {
        LinkTokenDigest link = linkFor(ann, CONFIRM, TEN);
        assertFalse(isConfirmed(ann));

        assertTrue(links.confirmEmail(link, after(5)));
        assertTrue(links.confirmEmail(link, after(23 * 60)));

        assertTrue(isConfirmed(ann));
        assertFalse(isConfirmed(ben));
        assertEquals(after(5), jdbc.queryForObject("SELECT email_confirmed_at FROM app_users WHERE id = ?",
                OffsetDateTime.class, ann.id()).toInstant());
    }

    @Test
    void anOldWrongOrOtherLinkConfirmsNothing() {
        assertFalse(links.confirmEmail(linkFor(ann, CONFIRM, TEN), after(24 * 60)));
        assertFalse(links.confirmEmail(digest(), TEN));
        assertFalse(links.confirmEmail(linkFor(ann, PASSWORD, TEN), after(1)));

        assertFalse(isConfirmed(ann));
    }

    /** It arrives without being asked for and works for a day, so it must not open the account. */
    @Test
    void aConfirmationLinkNeverChangesThePassword() {
        LinkTokenDigest confirm = linkFor(ann, CONFIRM, TEN);

        assertFalse(links.canChoosePassword(confirm, after(1)));
        assertEquals(Optional.empty(), links.choosePassword(confirm, NEW, after(1)));
        assertEquals(OLD, hashOf(ann));
    }

    /** Somebody who came with Google and has no password yet. */
    @Test
    void anAccountWithoutAPasswordGetsItsFirstOneWithALink() {
        jdbc.update("DELETE FROM password_credentials WHERE user_id = ?", ann.id());

        Account changed = links.choosePassword(linkFor(ann, PASSWORD, TEN), NEW, after(1)).orElseThrow();

        assertEquals(ann.id(), changed.id());
        assertEquals(NEW, hashOf(ann));
        assertEquals(OLD, hashOf(ben));
    }

    /** The earlier links went to the wrong address, where a stranger may read them. */
    @Test
    void aCorrectedEmailEndsTheEarlierLinks() {
        LinkTokenDigest confirm = linkFor(ann, CONFIRM, TEN);
        LinkTokenDigest password = linkFor(ann, PASSWORD, TEN);
        Email right = Email.of("ann@right-school.com");
        LinkTokenDigest next = digest();

        assertEquals(EmailCorrection.CORRECTED,
                links.correctEmail(new NewEmailLink(ann.id(), right, CONFIRM, next, after(1))));

        assertFalse(links.confirmEmail(confirm, after(2)));
        assertFalse(links.canChoosePassword(password, after(2)));
        assertEquals(new Account(ann.id(), right, TEN, false), accounts.findById(ann.id()).orElseThrow());
        assertEquals(OLD, accounts.findByEmail(right).orElseThrow().passwordHash());
        assertTrue(links.confirmEmail(next, after(2)));
    }

    @Test
    void anEmailThatCannotBeCorrectedChangesNothing() {
        assertEquals(EmailCorrection.EMAIL_TAKEN, correct(ann, BEN, after(1)));

        LinkTokenDigest link = linkFor(ann, CONFIRM, after(2));
        links.confirmEmail(link, after(3));
        assertEquals(EmailCorrection.ALREADY_CONFIRMED, correct(ann, Email.of("new@school.com"), after(4)));

        linkFor(ben, CONFIRM, after(5));
        linkFor(ben, CONFIRM, after(6));
        LinkTokenDigest third = linkFor(ben, CONFIRM, after(7));
        assertEquals(EmailCorrection.TOO_MANY_LINKS, correct(ben, Email.of("new@school.com"), after(8)));

        assertEquals(List.of("ann@school.com", "ben@school.com"),
                jdbc.queryForList("SELECT email FROM app_users ORDER BY id", String.class));
        assertTrue(links.confirmEmail(third, after(8)));
    }

    @Test
    void typingTheSameEmailAgainJustSendsANewLink() {
        LinkTokenDigest next = digest();

        assertEquals(EmailCorrection.CORRECTED,
                links.correctEmail(new NewEmailLink(ann.id(), ANN, CONFIRM, next, after(1))));

        assertTrue(links.confirmEmail(next, after(2)));
    }

    /** Someone registers with the email at the same moment. The database's message quotes it, the log must not. */
    @Test
    void whenAnotherAccountTakesTheEmailAtTheSameMomentNothingChanges(CapturedOutput log) throws Exception {
        Email wanted = Email.of("wanted@school.com");
        var registered = new CountDownLatch(1);
        var commit = new CountDownLatch(1);
        Future<?> other = threads.submit(() -> new TransactionTemplate(transactions).executeWithoutResult(status -> {
            accounts.createIfEmailFree(new NewAccount(wanted, OLD, TEN));
            registered.countDown();
            awaitQuietly(commit);
        }));
        assertTrue(registered.await(10, TimeUnit.SECONDS));

        Callable<EmailCorrection> correction = () -> correct(ann, wanted, after(1));
        Future<EmailCorrection> corrected = threads.submit(correction);
        assertThrows(TimeoutException.class, () -> corrected.get(300, TimeUnit.MILLISECONDS));
        commit.countDown();
        other.get(10, TimeUnit.SECONDS);

        assertEquals(EmailCorrection.EMAIL_TAKEN, corrected.get(10, TimeUnit.SECONDS));
        assertEquals(Optional.of(ann), accounts.findById(ann.id()));
        assertFalse(log.getAll().contains("wanted@school.com"), log.getAll());
    }

    /** Otherwise the old password would be gone while a stolen login goes on. */
    @Test
    void whenTheLoginsCannotBeEndedEverythingStays() {
        LinkTokenDigest link = linkFor(ann, PASSWORD, TEN);
        saveLogin("ann's laptop", ann);
        jdbc.execute("CREATE TABLE keeps_logins AS SELECT primary_id FROM spring_session");
        jdbc.execute("ALTER TABLE keeps_logins ADD FOREIGN KEY (primary_id) REFERENCES spring_session");
        try {
            assertThrows(DataIntegrityViolationException.class, () -> links.choosePassword(link, NEW, after(1)));
        } finally {
            jdbc.execute("DROP TABLE keeps_logins");
        }

        assertEquals(OLD, hashOf(ann));
        assertFalse(isConfirmed(ann));
        assertTrue(links.canChoosePassword(link, after(1)));
    }

    /** Whoever changes the password because a stranger can read their emails must be safe from an open link. */
    @Test
    void changingThePasswordEndsTheOpenLinks() {
        LinkTokenDigest link = linkFor(ann, PASSWORD, TEN);
        LinkTokenDigest bensLink = linkFor(ben, PASSWORD, TEN);

        assertTrue(accounts.changeAndEndLogins(ann.id(), OLD, NEW));

        assertFalse(links.canChoosePassword(link, after(1)));
        assertTrue(links.canChoosePassword(bensLink, after(1)));
    }

    private LinkTokenDigest linkFor(Account account, LinkPurpose purpose, Instant now) {
        NewEmailLink link = newLink(account, purpose, now);
        assertTrue(links.createIfAllowed(link));
        return link.digest();
    }

    private EmailCorrection correct(Account account, Email email, Instant now) {
        return links.correctEmail(new NewEmailLink(account.id(), email, CONFIRM, digest(), now));
    }

    private static NewEmailLink newLink(Account account, LinkPurpose purpose, Instant now) {
        return new NewEmailLink(account.id(), account.email(), purpose, digest(), now);
    }

    private static LinkTokenDigest digest() {
        return LinkToken.random(new SecureRandom()).digest();
    }

    private static Instant after(int minutes) {
        return TEN.plus(Duration.ofMinutes(minutes));
    }

    private PasswordHash hashOf(Account account) {
        return links.findByAccountId(account.id()).orElseThrow().passwordHash();
    }

    private boolean isConfirmed(Account account) {
        return accounts.findById(account.id()).orElseThrow().emailConfirmed();
    }

    /** A login as Spring Session saves it: under the account's ID. */
    private void saveLogin(String name, Account account) {
        jdbc.update("""
                INSERT INTO spring_session (primary_id, session_id, creation_time, last_access_time,
                    max_inactive_interval, expiry_time, principal_name)
                VALUES (?, ?, 0, 0, 1800, 1800000, ?)
                """, name, name, Long.toString(account.id()));
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
