package io.github.cellul4r.max_flow_racer.account;

import static io.github.cellul4r.max_flow_racer.support.Browser.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.util.UriComponentsBuilder;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;

import io.github.cellul4r.max_flow_racer.support.Browser;
import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;
import io.github.cellul4r.max_flow_racer.support.PretendGoogle;
import io.github.cellul4r.max_flow_racer.support.TestAccounts;
import io.github.cellul4r.max_flow_racer.support.TestInbox;
import io.github.cellul4r.max_flow_racer.support.PretendGoogle.Person;

/**
 * Logging in with Google for real: HTTP, the login cookie, Spring Security,
 * Spring Session, Postgres and the emails. Only Google itself is a
 * {@link PretendGoogle} on this computer.
 */
@SpringBootTest(properties = {"GOOGLE_CLIENT_ID=" + PretendGoogle.CLIENT_ID,
        "GOOGLE_CLIENT_SECRET=" + PretendGoogle.CLIENT_SECRET})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class GoogleLoginIntegrationTest extends PostgresContainerTest {
    private static final PretendGoogle GOOGLE = new PretendGoogle();
    private static final String PASSWORD = "blue-river7";
    private static final String MY_GAMES = "http://localhost:5173/host/games";
    private static final String LOGIN_PAGE = "http://localhost:5173/login?google=";

    @TestConfiguration
    static class NotTheRealGoogle {
        @Bean
        @Primary
        ClientRegistration.Builder pretendAddresses() {
            return GOOGLE.addresses();
        }
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private Browser browser;

    @BeforeEach
    void openABrowser() {
        GOOGLE.behaveWell();
        browser = new Browser(mvc);
    }

    @Test
    void theLinkSendsTheBrowserToGoogle() throws Exception {
        MockHttpServletResponse answer = browser.send(get("/api/login/google"));

        assertEquals(302, answer.getStatus());
        var page = UriComponentsBuilder.fromUriString(answer.getRedirectedUrl()).build();
        Map<String, String> asked = page.getQueryParams().toSingleValueMap();
        assertEquals("https://accounts.google.com/o/oauth2/v2/auth",
                page.getScheme() + "://" + page.getHost() + page.getPath());
        assertEquals(PretendGoogle.CLIENT_ID, asked.get("client_id"));
        assertEquals("code", asked.get("response_type"));
        assertEquals("openid email", decoded(asked.get("scope")), "no name and no photo");
        assertEquals("select_account", asked.get("prompt"), "on a shared computer Google must ask who it is");
        assertEquals("S256", asked.get("code_challenge_method"));
        for (String secret : List.of("state", "nonce", "code_challenge")) {
            assertTrue(asked.get(secret).length() >= 40, secret);
        }
    }

    /** A request can name any site, and Google's code would go there. */
    @Test
    void theAddressToComeBackToIsNeverTakenFromTheRequest() throws Exception {
        String page = browser.send(get("/api/login/google").header("Host", "evil.example")
                .header("X-Forwarded-Host", "evil.example").header("Referer", "https://evil.example/"))
                .getRedirectedUrl();

        assertEquals(PretendGoogle.COME_BACK_TO, decoded(
                UriComponentsBuilder.fromUriString(page).build().getQueryParams().getFirst("redirect_uri")));
    }

    @Test
    void aNewPersonGetsAnAccountAndIsLoggedIn() throws Exception {
        Person kim = Person.atSchool(newId(), "kim.new@school.com");

        assertEquals(MY_GAMES, logInAs(kim));

        String me = whoAmI();
        assertEquals("kim.new@school.com", JsonPath.read(me, "$.email"));
        assertEquals(true, JsonPath.read(me, "$.emailConfirmed"));
        assertEquals(false, JsonPath.read(me, "$.hasPassword"));
        assertEquals(List.of(), TestInbox.shared().emailsTo("kim.new@school.com"));
    }

    @Test
    void theRulesOfTheLoginAreTheSameAsWithAPassword() throws Exception {
        logInAs(Person.atSchool(newId(), "kim.rules@school.com"));

        String me = whoAmI();
        Duration left = Duration.between(Instant.parse(JsonPath.read(me, "$.serverTime")),
                Instant.parse(JsonPath.read(me, "$.loginEndsAt")));
        assertEquals(8, Math.round(left.toSeconds() / 3600.0), "hours left");
        assertEquals(1800, jdbc.queryForObject("SELECT max_inactive_interval FROM spring_session "
                + "WHERE principal_name = ?", Integer.class, Long.toString(idOf("kim.rules@school.com"))));
        assertEquals(200, browser.send(post("/api/login/extend")).getStatus());
        assertEquals(false, JsonPath.read(whoAmI(), "$.canExtend"));
        assertEquals(204, browser.send(post("/api/logout")).getStatus());
        assertEquals(401, browser.whoIsLoggedIn());
    }

    @Test
    void theNextTimeItIsTheSameAccountAlsoWithAnotherEmail() throws Exception {
        String id = newId();
        logInAs(Person.atSchool(id, "kim.again@school.com"));
        long account = idOf("kim.again@school.com");

        browser = new Browser(mvc);
        assertEquals(MY_GAMES, logInAs(Person.atSchool(id, "kim.married@school.com")));

        assertEquals("kim.again@school.com", JsonPath.read(whoAmI(), "$.email"));
        assertEquals(account, idOf("kim.again@school.com"));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM app_users WHERE email = 'kim.married@school.com'",
                Integer.class));
    }

    @Test
    void afterwardsBothWaysWorkForAConfirmedPasswordAccount() throws Exception {
        register("ann.both@school.com");
        jdbc.update("UPDATE app_users SET email_confirmed_at = created_at WHERE email = 'ann.both@school.com'");
        var phone = new Browser(mvc);
        phone.logIn("ann.both@school.com", PASSWORD);

        assertEquals(MY_GAMES, logInAs(Person.atSchool(newId(), "ann.both@school.com")));

        assertEquals("ann.both@school.com", JsonPath.read(whoAmI(), "$.email"));
        assertEquals(200, phone.whoIsLoggedIn());
        assertEquals(200, new Browser(mvc).logIn("ann.both@school.com", PASSWORD));
        TestInbox.shared().await("ann.both@school.com", "log in to MaxFlow Racer with Google");
    }

    /** Tom registered Ann's address first and waits for her to use the site. */
    @Test
    void aStrangersPasswordForMyEmailIsGone() throws Exception {
        register("ann.first@school.com");
        long account = idOf("ann.first@school.com");
        var tom = new Browser(mvc);
        tom.logIn("ann.first@school.com", PASSWORD);

        assertEquals(MY_GAMES, logInAs(Person.atSchool(newId(), "ann.first@school.com")));

        assertEquals(401, tom.whoIsLoggedIn());
        assertEquals(401, tom.logIn("ann.first@school.com", PASSWORD));
        assertEquals(200, browser.whoIsLoggedIn());
        assertEquals(account, idOf("ann.first@school.com"), "the games stay");
        String email = TestInbox.shared().await("ann.first@school.com", "password was removed").text();
        assertTrue(email.contains("http://localhost:5173/forgot-password"), email);
    }

    @Test
    void someoneWithoutAPasswordCanChooseOneByEmail() throws Exception {
        logInAs(Person.atSchool(newId(), "kim.chooses@school.com"));

        browser.send(json(post("/api/forgot-password"), "email", "kim.chooses@school.com"));
        String email = TestInbox.shared().await("kim.chooses@school.com", "Choose a new").text();
        String link = email.lines().filter(line -> line.contains("#")).findFirst().orElseThrow();
        assertEquals(204, browser.send(json(post("/api/new-password"),
                "token", link.substring(link.indexOf('#') + 1), "newPassword", PASSWORD)).getStatus());

        assertEquals(200, browser.logIn("kim.chooses@school.com", PASSWORD));
        assertEquals(true, JsonPath.read(whoAmI(), "$.hasPassword"));
    }

    /** So a cookie that somebody knew before is worthless, and whoever was logged in here before is out. */
    @Test
    void theLoginIsNewAndEndsTheEarlierOneOfThisBrowser() throws Exception {
        register("ben.before@school.com");
        browser.logIn("ben.before@school.com", PASSWORD);
        Browser copyOfBensCookie = browser.thief();
        String page = toGoogle();
        Browser copyFromTheWay = browser.thief();

        comeBack(GOOGLE.signIn(page, Person.atSchool(newId(), "kim.after@school.com")));

        assertEquals("kim.after@school.com", JsonPath.read(whoAmI(), "$.email"));
        assertNotEquals(copyFromTheWay.cookieValue(), browser.cookieValue());
        assertEquals(401, copyOfBensCookie.whoIsLoggedIn());
        assertEquals(401, copyFromTheWay.whoIsLoggedIn());
        assertEquals(0, loginsOf("ben.before@school.com"));
    }

    @Test
    void theLoginRemembersOnlyOurNumberOfTheAccount() throws Exception {
        String id = newId();
        logInAs(Person.atSchool(id, "kim.private@school.com"));

        String login = Long.toString(idOf("kim.private@school.com"));
        List<Map<String, Object>> remembered = jdbc.queryForList("""
                SELECT attribute_name, encode(attribute_bytes, 'escape') AS bytes FROM spring_session_attributes
                JOIN spring_session ON primary_id = session_primary_id WHERE principal_name = ?
                """, login);
        assertEquals(List.of("SPRING_SECURITY_CONTEXT"),
                remembered.stream().map(attribute -> attribute.get("attribute_name")).toList());
        String bytes = remembered.getFirst().get("bytes").toString();
        for (String googles : List.of(id, "kim.private", "googles-key", "oauth2", "Oidc")) {
            assertFalse(bytes.contains(googles), googles);
        }
    }

    /** Google's number of a person looks like our number of an account, so it must never become a login. */
    @Test
    void whoeverIsRefusedIsNotLoggedInAsAnybody() throws Exception {
        register("ann.numbers@school.com");
        String annsNumberHere = Long.toString(idOf("ann.numbers@school.com"));

        String page = logInAs(new Person(annsNumberHere, "ann.numbers@school.com", true, null));

        assertEquals(LOGIN_PAGE + "use-password", page);
        assertEquals(401, browser.whoIsLoggedIn());
        assertEquals(0, loginsOf("ann.numbers@school.com"));
    }

    @Test
    void anEmailThatGoogleHasNotCheckedOpensNothing() throws Exception {
        assertEquals(LOGIN_PAGE + "email-not-confirmed",
                logInAs(new Person(newId(), "kim.unchecked@school.com", false, "school.com")));

        assertEquals(401, browser.whoIsLoggedIn());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM app_users WHERE email = 'kim.unchecked@school.com'",
                Integer.class));
    }

    @Test
    void cancellingAtGoogleLeavesNothingBehind(CapturedOutput log) throws Exception {
        int before = savedSessions();
        String page = toGoogle();
        assertEquals(before + 1, savedSessions());

        assertEquals(LOGIN_PAGE + "cancelled", comeBack(GOOGLE.cancel(page)));

        assertEquals(before, savedSessions());
        assertEquals(401, browser.whoIsLoggedIn());
        assertFalse(log.getAll().contains("Logging in with Google failed"), log.getAll());
    }

    @Test
    void someoneWhoIsLoggedInStaysLoggedInWhenItDoesNotWork() throws Exception {
        register("ben.stays@school.com");
        browser.logIn("ben.stays@school.com", PASSWORD);

        assertEquals(LOGIN_PAGE + "cancelled", comeBack(GOOGLE.cancel(toGoogle())));
        assertEquals("ben.stays@school.com", JsonPath.read(whoAmI(), "$.email"));
        assertEquals(LOGIN_PAGE + "email-not-confirmed",
                logInAs(new Person(newId(), "tom.stays@school.com", false, null)));

        assertEquals("ben.stays@school.com", JsonPath.read(whoAmI(), "$.email"));
        assertEquals(1800, jdbc.queryForObject("SELECT max_inactive_interval FROM spring_session "
                + "WHERE principal_name = ?", Integer.class, Long.toString(idOf("ben.stays@school.com"))));
    }

    /** Somebody clicks and closes the page: that is no login, so it needn't be kept for half an hour. */
    @Test
    void anAttemptIsForgottenAfterTenMinutes() throws Exception {
        toGoogle();

        assertEquals(600, jdbc.queryForObject("""
                SELECT max_inactive_interval FROM spring_session ORDER BY creation_time DESC LIMIT 1
                """, Integer.class));
        assertEquals(401, browser.whoIsLoggedIn());
    }

    /** Otherwise a stranger could make my browser log in to their account, or use up a code they found. */
    @Test
    void onlyTheBrowserThatWentToGoogleCanComeBackAndOnlyOnce() throws Exception {
        URI back = GOOGLE.signIn(toGoogle(), Person.atSchool(newId(), "kim.once@school.com"));
        URI madeUp = PretendGoogle.comeBack("made-up", "code", "4%2F0Ab");

        Browser kims = browser;
        browser = new Browser(mvc);
        assertEquals(LOGIN_PAGE + "failed", comeBack(back));
        assertEquals(LOGIN_PAGE + "failed", comeBack(madeUp));
        assertEquals(LOGIN_PAGE + "failed", comeBack(URI.create("/api/login/google/callback")));
        assertEquals(401, browser.whoIsLoggedIn());

        browser = kims;
        assertEquals(LOGIN_PAGE + "failed", comeBack(madeUp));
        assertEquals(MY_GAMES, comeBack(back));
        assertEquals(LOGIN_PAGE + "failed", comeBack(back));
        assertEquals(200, browser.whoIsLoggedIn());
    }

    static List<Arguments> lies() {
        return List.of(
                lie("for another site", note -> note.audience("another-site").claim("azp", "another-site")),
                lie("from somebody else", note -> note.issuer("https://accounts.evil.example")),
                lie("too old", note -> note.issueTime(ago(7200)).expirationTime(ago(3600))),
                lie("for another attempt", note -> note.claim("nonce", "another")),
                lie("without the attempt", note -> note.claim("nonce", null)),
                lie("without an email", note -> note.claim("email", null)),
                lie("without a person", note -> note.subject(null)));
    }

    @ParameterizedTest(name = "a note {0}")
    @MethodSource("lies")
    void aWrongNoteOpensNothing(String name, Consumer<JWTClaimsSet.Builder> lie) throws Exception {
        GOOGLE.lie(lie);

        assertEquals(LOGIN_PAGE + "failed", logInAs(Person.atSchool(newId(), "kim.lies@school.com")));

        assertEquals(401, browser.whoIsLoggedIn());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM app_users WHERE email = 'kim.lies@school.com'",
                Integer.class));
    }

    @Test
    void aNoteThatGoogleDidNotSignOpensNothing() throws Exception {
        GOOGLE.signWith(JWSAlgorithm.RS256, new RSASSASigner(PretendGoogle.newKey()));
        assertEquals(LOGIN_PAGE + "failed", logInAs(Person.atSchool(newId(), "kim.forged@school.com")));

        GOOGLE.signWith(JWSAlgorithm.HS256, new MACSigner(PretendGoogle.CLIENT_SECRET.repeat(4)));
        assertEquals(LOGIN_PAGE + "failed", logInAs(Person.atSchool(newId(), "kim.forged@school.com")));

        assertEquals(401, browser.whoIsLoggedIn());
    }

    @Test
    void googleCanChangeItsKeyAtAnyTime() throws Exception {
        assertEquals(MY_GAMES, logInAs(Person.atSchool(newId(), "kim.key1@school.com")));
        GOOGLE.changeKey();

        assertEquals(MY_GAMES, logInAs(Person.atSchool(newId(), "kim.key2@school.com")));
    }

    /** Spring would wait 30 seconds for each answer, and every waiting person holds one of the server's threads. */
    @ParameterizedTest
    @ValueSource(strings = {"/token", "/certs"})
    void whenGoogleNeverAnswersThePersonWaitsAFewSeconds(String silent) throws Exception {
        GOOGLE.changeKey();
        URI back = GOOGLE.signIn(toGoogle(), Person.atSchool(newId(), "kim.waits@school.com"));
        GOOGLE.neverAnswer(silent);
        long start = System.nanoTime();

        assertEquals(LOGIN_PAGE + "failed", comeBack(back));

        long seconds = Duration.ofNanos(System.nanoTime() - start).toSeconds();
        assertTrue(seconds < 5, seconds + " seconds");
    }

    /** The person sees the login page then, and never JSON or a white page. */
    @ParameterizedTest(name = "{0} {1}")
    @CsvSource(quoteCharacter = '`', value = {
            "500, <html>Something broke</html>", "503, ``", "200, hello", "200, {}", "200, []",
            "200, `{\"access_token\": \"googles-key\", \"token_type\": \"Bearer\"}`",
            "200, `{\"access_token\": \"googles-key\", \"token_type\": \"Bearer\", \"id_token\": \"no.real.note\"}`"})
    void aStrangeAnswerFromGoogleEndsOnTheLoginPage(int status, String answer) throws Exception {
        GOOGLE.answerStrangely(status, answer);

        assertEquals(LOGIN_PAGE + "failed", logInAs(Person.atSchool(newId(), "kim.strange@school.com")));

        assertEquals(401, browser.whoIsLoggedIn());
    }

    /** What went wrong helps whoever runs the server; who it was and what Google said stays out of the log. */
    @Test
    void theLogNamesTheProblemAndNoPersonAndNoSecret(CapturedOutput log) throws Exception {
        GOOGLE.answerStrangely(401, "{\"error\": \"invalid_client\", \"error_description\": \"secret words\"}");
        String page = toGoogle();
        URI back = GOOGLE.signIn(page, Person.atSchool("112233445566", "kim.logged@school.com"));

        assertEquals(LOGIN_PAGE + "failed", comeBack(back));
        GOOGLE.behaveWell();
        logInAs(Person.atSchool("112233445566", "kim.logged@school.com"));

        assertTrue(log.getAll().lines().anyMatch(line -> line.contains("Logging in with Google failed")
                && line.contains("Unauthorized")), log.getAll());
        for (String secret : List.of("kim.logged", "112233445566", "secret words", "googles-key",
                PretendGoogle.CLIENT_SECRET, UriComponentsBuilder.fromUri(back).build().getQueryParams()
                        .getFirst("code"))) {
            assertFalse(log.getAll().contains(secret), secret);
        }
    }

    /** The browser brings the error's name, so a stranger could write lines of their own into the log. */
    @Test
    void anErrorThatIsNoneOfGooglesIsNotWrittenDown(CapturedOutput log) throws Exception {
        String state = UriComponentsBuilder.fromUriString(toGoogle()).build().getQueryParams().getFirst("state");

        assertEquals(LOGIN_PAGE + "failed", comeBack(PretendGoogle.comeBack(state, "error", "x%0Afake%20line")));

        assertTrue(log.getAll().contains("Logging in with Google failed: unknown"), log.getAll());
        assertFalse(log.getAll().contains("fake line"), log.getAll());
    }

    /** So the login page knows whether to show the button. */
    @Test
    void theLoginPageCanAskWhetherGoogleIsOn() throws Exception {
        assertEquals("{\"google\":true}", browser.send(get("/api/login/methods")).getContentAsString());
    }

    @Test
    void theOtherLoginUrlsWorkAsBefore() throws Exception {
        assertEquals(401, browser.send(post("/api/login/extend")).getStatus());
        assertEquals(401, browser.send(get("/api/login/facebook")).getStatus());
        assertEquals(401, browser.send(post("/api/login/google")).getStatus());
        assertEquals(401, browser.send(post("/api/login/google/callback")).getStatus());
    }

    private String logInAs(Person person) throws Exception {
        return comeBack(GOOGLE.signIn(toGoogle(), person));
    }

    /** Clicks "Log in with Google" and returns the page at Google. */
    private String toGoogle() throws Exception {
        return browser.send(get("/api/login/google")).getRedirectedUrl();
    }

    /** Comes back from Google, which is another website, and returns the page where the browser ends up. */
    private String comeBack(URI address) throws Exception {
        MockHttpServletResponse answer = browser.send(get(address).header("Sec-Fetch-Site", "cross-site"));
        assertEquals(302, answer.getStatus());
        return answer.getRedirectedUrl();
    }

    private String whoAmI() throws Exception {
        return browser.send(get("/api/accounts/me")).getContentAsString();
    }

    private void register(String email) throws Exception {
        assertEquals(201, new Browser(mvc).register(email, PASSWORD));
    }

    private long idOf(String email) {
        return TestAccounts.withEmail(jdbc, email);
    }

    private int loginsOf(String email) {
        return jdbc.queryForObject("SELECT count(*) FROM spring_session WHERE principal_name = ?", Integer.class,
                Long.toString(idOf(email)));
    }

    private int savedSessions() {
        return jdbc.queryForObject("SELECT count(*) FROM spring_session", Integer.class);
    }

    private static Arguments lie(String name, Consumer<JWTClaimsSet.Builder> lie) {
        return Arguments.of(name, lie);
    }

    private static Date ago(long seconds) {
        return Date.from(Instant.now().minusSeconds(seconds));
    }

    private static String newId() {
        return "google-" + UUID.randomUUID();
    }

    private static String decoded(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }
}
