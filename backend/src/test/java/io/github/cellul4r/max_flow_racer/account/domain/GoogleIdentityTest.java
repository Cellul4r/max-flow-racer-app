package io.github.cellul4r.max_flow_racer.account.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** What Google says about a person, and how much it proves (HOST-AUTH HA-5). */
class GoogleIdentityTest {
    private static final Email ANN = Email.of("ann@school.com");

    /**
     * Google's own rule: it knows who has a Gmail or a Google Workspace address
     * today. Any other address was checked once, and may have a new owner.
     */
    @ParameterizedTest(name = "{0}, confirmed: {1}, Workspace: {2}")
    @CsvSource({
            "ann@gmail.com, true, false, true",
            "ann@school.com, true, true, true",
            "ann@yahoo.com, true, false, false",
            "ann@mygmail.com, true, false, false",
            "ann@gmail.com.example.org, true, false, false",
            "ann@gmail.com, false, false, false",
            "ann@school.com, false, true, false"})
    void googleVouchesOnlyForAddressesItRunsItself(String email, boolean confirmed, boolean workspace,
            boolean vouches) {
        assertEquals(vouches, new GoogleIdentity("1234", Email.of(email), confirmed, workspace).vouchesForEmail());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " ")
    void needsGooglesNumberOfThePerson(String missing) {
        assertThrows(IllegalArgumentException.class, () -> new GoogleIdentity(missing, ANN, true, true));
    }

    @Test
    void needsAnEmailAndANumberOfAtMost255Characters() {
        assertThrows(IllegalArgumentException.class, () -> new GoogleIdentity("1234", null, true, true));
        assertThrows(IllegalArgumentException.class, () -> new GoogleIdentity("1".repeat(256), ANN, true, true));
        assertEquals("1".repeat(255), new GoogleIdentity("1".repeat(255), ANN, true, true).googleId());
    }
}
