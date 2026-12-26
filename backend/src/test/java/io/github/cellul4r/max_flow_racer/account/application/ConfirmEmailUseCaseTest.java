package io.github.cellul4r.max_flow_racer.account.application;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.account.application.error.LinkNotWorkingException;
import io.github.cellul4r.max_flow_racer.account.application.support.LinkFixtures;
import io.github.cellul4r.max_flow_racer.account.domain.LinkPurpose;

/** Opening the link in the email after registering (HOST-AUTH HA-6). Nobody needs to be logged in for it. */
class ConfirmEmailUseCaseTest {
    private final LinkFixtures given = new LinkFixtures();
    private final EmailLinks links = new EmailLinks(given.links, given.random, given.clock);
    private final ConfirmEmailUseCase confirm = new ConfirmEmailUseCase(given.links, given.clock);
    private final String link = links.create(given.ann, LinkPurpose.CONFIRM_EMAIL).orElseThrow().value();

    @Test
    void theEmailIsConfirmedAndClickingTwiceDoesNoHarm() {
        confirm.execute(link);
        confirm.execute(link);

        assertTrue(given.isConfirmed(given.ann));
        assertFalse(given.isConfirmed(given.ben));
    }

    @Test
    void afterADayTheLinkNoLongerWorks() {
        given.clock.forward(Duration.ofHours(24));

        assertThrows(LinkNotWorkingException.class, () -> confirm.execute(link));
        assertFalse(given.isConfirmed(given.ann));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"abc", "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8"})
    void aMadeUpLinkConfirmsNothing(String madeUp) {
        assertThrows(LinkNotWorkingException.class, () -> confirm.execute(madeUp));
    }

    @Test
    void needsTheLinksAndTheTime() {
        assertThrows(IllegalArgumentException.class, () -> new ConfirmEmailUseCase(null, given.clock));
        assertThrows(IllegalArgumentException.class, () -> new ConfirmEmailUseCase(given.links, null));
        assertThrows(IllegalArgumentException.class, () -> new EmailLinks(null, given.random, given.clock));
        assertThrows(IllegalArgumentException.class, () -> new EmailLinks(given.links, null, given.clock));
        assertThrows(IllegalArgumentException.class, () -> new EmailLinks(given.links, given.random, null));
    }
}
