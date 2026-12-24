package io.github.cellul4r.max_flow_racer.account.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The email a host registers and logs in with (FR-002). */
class EmailTest {

    @Test
    void removesTheSpacesAroundAnEmail() {
        assertEquals("ann@school.com", Email.of("  ann@school.com ").value());
    }

    @Test
    void ignoresCapitalsSoOnePersonHasOneAccount() {
        assertEquals(Email.of("ann@school.com"), Email.of("Ann@School.com"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void saysWhenTheEmailIsMissing(String typed) {
        assertEquals(Optional.of(EmailProblem.MISSING), Email.validate(typed));
    }

    @ParameterizedTest
    @ValueSource(strings = { "ann", "ann@", "@school.com", "ann@school" })
    void refusesAnUnfinishedEmail(String typed) {
        assertEquals(Optional.of(EmailProblem.INVALID), Email.validate(typed));
    }

    /** Such text could add another receiver or header to the emails sent to this address (HA-6). */
    @ParameterizedTest
    @ValueSource(strings = { "ann,bob@school.com", "ann@school.com\nBcc: bob", "ann bob@school.com",
            "<ann@school.com>" })
    void refusesCharactersThatCouldAddAnotherReceiver(String typed) {
        assertEquals(Optional.of(EmailProblem.INVALID), Email.validate(typed));
    }

    @ParameterizedTest
    @ValueSource(strings = { "ann+math@school.com", "a.b@mail.school.ac.th", "o'neil@school.com" })
    void acceptsUnusualButRealEmails(String typed) {
        assertEquals(Optional.empty(), Email.validate(typed));
    }

    @Test
    void acceptsAtMost254Characters() {
        String domain = "@school.com"; // 11 characters

        assertEquals(Optional.empty(), Email.validate("a".repeat(243) + domain));
        assertEquals(Optional.of(EmailProblem.INVALID), Email.validate("a".repeat(244) + domain));
    }

    @Test
    void refusesAHugeTextWithoutFailing() {
        assertEquals(Optional.of(EmailProblem.INVALID), Email.validate("ann@" + "a.".repeat(100_000) + "com"));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "ann@school")
    void neverHoldsAnInvalidEmail(String typed) {
        assertThrows(IllegalArgumentException.class, () -> Email.of(typed));
    }

    @ParameterizedTest
    @ValueSource(strings = { "Ann@School.com", " ann@school.com" })
    void theConstructorRefusesAnEmailThatOfWouldChange(String unchanged) {
        assertThrows(IllegalArgumentException.class, () -> new Email(unchanged));
    }
}
