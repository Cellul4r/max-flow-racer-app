package io.github.cellul4r.max_flow_racer.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import io.github.cellul4r.max_flow_racer.support.Browser;
import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;
import io.github.cellul4r.max_flow_racer.support.TestInbox;

/** The links in emails for real: HTTP, Postgres, and the emails as they arrive in an inbox. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EmailLinksApiIntegrationTest extends PostgresContainerTest {
    private static final String OLD = "blue-river7";
    private static final String NEW = "green-lake8";
    private static final String CONFIRM = "confirm your email";
    private static final String FORGOT = "new MaxFlow Racer password";

    @Autowired
    private MockMvc mvc;
    private final TestInbox inbox = TestInbox.shared();
    private Browser laptop;
    private Browser phone;

    @BeforeEach
    void openTwoBrowsers() {
        laptop = new Browser(mvc);
        phone = new Browser(mvc);
    }

    /** They host before that, and open the link on another device, where nobody is logged in. */
    @Test
    void whoeverRegistersConfirmsTheirEmailWithTheLink() throws Exception {
        String ann = "confirms@school.com";
        registerAndLogIn(ann);
        assertEquals(false, emailConfirmed());
        assertEquals(200, laptop.send(get("/api/game-configurations")).getStatus());
        String secret = secretIn(ann, CONFIRM, "/confirm-email");

        assertEquals(204, confirm(secret));
        assertEquals(204, confirm(secret));

        assertEquals(true, emailConfirmed());
        assertEquals(409, laptop.send(post("/api/accounts/me/confirmation-email")).getStatus());
    }

    @Test
    void whoeverForgotTheirPasswordChoosesANewOneWithTheLink() throws Exception {
        String ann = "forgets@school.com";
        registerAndLogIn(ann);
        assertEquals(204, forgot(ann).getStatus());
        String secret = secretIn(ann, FORGOT, "/new-password");
        assertEquals(400, choose(secret, "short").getStatus());

        assertEquals(204, choose(secret, NEW).getStatus());

        assertEquals(401, laptop.whoIsLoggedIn(), "every login ended");
        assertEquals(401, phone.whoIsLoggedIn(), "the link logs nobody in");
        assertEquals(401, laptop.logIn(ann, OLD));
        assertEquals(200, laptop.logIn(ann, NEW));
        assertEquals(true, emailConfirmed());
        assertEquals(410, choose(secret, OLD).getStatus());
        inbox.await(ann, "password was changed");
    }

    /** Byte for byte the same answer, and no email for a stranger. */
    @Test
    void nobodyLearnsWhichEmailsHaveAnAccount() throws Exception {
        registerAndLogIn("known@school.com");
        MockHttpServletResponse known = forgot("known@school.com");
        MockHttpServletResponse unknown = forgot("unknown@school.com");

        assertEquals(known.getStatus(), unknown.getStatus());
        assertEquals(known.getContentAsString(), unknown.getContentAsString());
        assertEquals(known.getHeaderNames(), unknown.getHeaderNames());
        inbox.await("known@school.com", FORGOT);
        assertEquals(0, inbox.emailsTo("unknown@school.com").size());
    }

    @Test
    void aMistypedEmailCanBeCorrected() throws Exception {
        registerAndLogIn("ann@scool.com");
        String wrong = secretIn("ann@scool.com", CONFIRM, "/confirm-email");

        var request = put("/api/accounts/me/email");
        MockHttpServletResponse answer = laptop.send(
                Browser.json(request, "email", "ann.corrects@school.com", "currentPassword", OLD));

        assertEquals(200, answer.getStatus());
        assertEquals(410, confirm(wrong));
        assertEquals(204, confirm(secretIn("ann.corrects@school.com", CONFIRM, "/confirm-email")));
        assertEquals(true, emailConfirmed());
        assertEquals(200, phone.logIn("ann.corrects@school.com", OLD));
    }

    private void registerAndLogIn(String email) throws Exception {
        assertEquals(201, laptop.register(email, OLD));
        assertEquals(200, laptop.logIn(email, OLD));
    }

    private MockHttpServletResponse forgot(String email) throws Exception {
        return phone.send(Browser.json(post("/api/forgot-password"), "email", email));
    }

    private MockHttpServletResponse choose(String secret, String password) throws Exception {
        return phone.send(Browser.json(post("/api/new-password"), "token", secret, "newPassword", password));
    }

    private int confirm(String secret) throws Exception {
        return phone.send(Browser.json(post("/api/confirm-email"), "token", secret)).getStatus();
    }

    private boolean emailConfirmed() throws Exception {
        return JsonPath.read(laptop.send(get("/api/accounts/me")).getContentAsString(), "$.emailConfirmed");
    }

    /** What stands after the # of the link in the email. */
    private String secretIn(String email, String subject, String page) {
        String text = inbox.await(email, subject).text();
        String start = "http://localhost:5173" + page + "#";
        assertTrue(text.contains(start), text);
        return text.substring(text.indexOf(start) + start.length()).lines().findFirst().orElseThrow();
    }
}
