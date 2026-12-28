package io.github.cellul4r.max_flow_racer.account.infrastructure.email;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.LinkToken;
import io.github.cellul4r.max_flow_racer.support.PretendTime;

/** How many emails the whole site sends in an hour (SEC-4b), with a pretend clock. */
@ExtendWith(OutputCaptureExtension.class)
class LimitedAccountEmailsTest {
    private static final Email ANN = Email.of("ann@school.com");
    private static final LinkToken LINK = new LinkToken("AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8");

    private final PretendTime time = new PretendTime();
    private final List<EmailMessage> sent = new ArrayList<>();
    private LimitedAccountEmails emails = limitedTo(100);

    @Test
    void sendsAQuarterOfWhatTheServiceAllowsToConfirmAtOnce(CapturedOutput log) {
        times(25, () -> emails.confirmEmail(ANN, LINK));
        assertEquals(25, sent.size());
        assertFalse(log.getOut().contains("Not sent"), log.getOut());

        emails.confirmEmail(ANN, LINK);

        assertEquals(25, sent.size());
        assertTrue(log.getOut().contains("Not sent: confirmation email (too many in the last hour)"), log.getOut());
        assertFalse(log.getOut().contains("ann"), "the log must not name the receiver");
        assertFalse(log.getOut().contains(LINK.value()), "the log must not hold the link");
    }

    /** Whoever forgot their password still gets a link while somebody registers thousands of strangers. */
    @Test
    void aFloodOfRegistrationsLeavesTheNewPasswordEmailsAlone(CapturedOutput log) {
        times(100, () -> emails.confirmEmail(ANN, LINK));
        sent.clear();

        times(100, () -> emails.chooseNewPassword(ANN, LINK));

        assertEquals(15, sent.size());
        assertTrue(log.getOut().contains("Not sent: new-password email (too many in the last hour)"), log.getOut());
    }

    /** They tell the owner that somebody may have taken the account, so no flood may hide them. */
    @Test
    void theWarningsAreAlwaysSent() {
        times(100, () -> emails.confirmEmail(ANN, LINK));
        times(100, () -> emails.chooseNewPassword(ANN, LINK));
        sent.clear();

        times(100, () -> {
            emails.passwordChanged(ANN);
            emails.passwordRemoved(ANN);
            emails.googleLoginAdded(ANN);
        });

        assertEquals(300, sent.size());
    }

    /** Azure's own free domain allows 10 an hour, and a domain of our own 100 at the start. */
    @ParameterizedTest
    @ValueSource(ints = {10, 100, 1_000})
    void neverSendsMoreThanTheServiceAllowsInAnyHour(int mostPerHour) {
        emails = limitedTo(mostPerHour);
        List<Integer> eachMinute = new ArrayList<>();
        for (int minute = 0; minute < 180; minute++) {
            sent.clear();
            untilRefused(mostPerHour, () -> emails.confirmEmail(ANN, LINK));
            untilRefused(mostPerHour, () -> emails.chooseNewPassword(ANN, LINK));
            eachMinute.add(sent.size());
            time.forward(Duration.ofMinutes(1));
        }

        for (int start = 0; start + 60 <= eachMinute.size(); start++) {
            int inThisHour = eachMinute.subList(start, start + 60).stream().mapToInt(Integer::intValue).sum();
            assertTrue(inThisHour <= mostPerHour * 8 / 10, inThisHour + " in the hour from minute " + start
                    + ", which leaves no room for the warnings");
        }
        assertTrue(eachMinute.get(0) >= 2, "a new host must get their link at once");
    }

    @Test
    void aServiceThatAllowsAlmostNothingIsAMistake() {
        assertThrows(IllegalArgumentException.class, () -> limitedTo(9));
    }

    private LimitedAccountEmails limitedTo(int mostPerHour) {
        return new LimitedAccountEmails(new AccountEmails(sent::add, new SiteAddress("https://race.example.com")),
                mostPerHour, time);
    }

    /** Sends as many as the limit allows now, and never more than {@code most} if there is none. */
    private void untilRefused(int most, Runnable send) {
        int before = -1;
        for (int i = 0; i < most && sent.size() > before; i++) {
            before = sent.size();
            send.run();
        }
    }

    private static void times(int number, Runnable work) {
        for (int i = 0; i < number; i++) {
            work.run();
        }
    }
}
