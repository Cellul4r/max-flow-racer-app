package io.github.cellul4r.max_flow_racer.livesession.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** A player's seat in one session: before saving (no IDs) and after. */
class ParticipantTest {
    private static final Nickname ALEX = Nickname.of("Alex");
    private static final SeatTokenDigest DIGEST = new SeatToken(SeatTokenTest.TOKEN).digest();
    private static final Instant JOINED = Instant.parse("2026-12-05T09:00:00Z");

    @Test
    void aNewSeatGetsItsIdsWhenSaved() {
        var seat = new NewParticipant(ALEX, Avatar.STAR, DIGEST, JOINED);

        assertEquals(new Participant(3, 8, ALEX, Avatar.STAR, JOINED), seat.withIds(3, 8));
    }

    @Test
    void aNewSeatNeedsEveryValue() {
        assertThrows(IllegalArgumentException.class, () -> new NewParticipant(null, Avatar.STAR, DIGEST, JOINED));
        assertThrows(IllegalArgumentException.class, () -> new NewParticipant(ALEX, null, DIGEST, JOINED));
        assertThrows(IllegalArgumentException.class, () -> new NewParticipant(ALEX, Avatar.STAR, null, JOINED));
        assertThrows(IllegalArgumentException.class, () -> new NewParticipant(ALEX, Avatar.STAR, DIGEST, null));
    }

    @ParameterizedTest
    @ValueSource(longs = { 0, -1 })
    void aSavedSeatNeedsPositiveIds(long id) {
        assertThrows(IllegalArgumentException.class, () -> new Participant(id, 8, ALEX, Avatar.STAR, JOINED));
        assertThrows(IllegalArgumentException.class, () -> new Participant(3, id, ALEX, Avatar.STAR, JOINED));
    }

    @Test
    void aSavedSeatNeedsEveryValue() {
        assertThrows(IllegalArgumentException.class, () -> new Participant(3, 8, null, Avatar.STAR, JOINED));
        assertThrows(IllegalArgumentException.class, () -> new Participant(3, 8, ALEX, null, JOINED));
        assertThrows(IllegalArgumentException.class, () -> new Participant(3, 8, ALEX, Avatar.STAR, null));
    }

    @Test
    void changingTheAvatarKeepsEverythingElse() {
        var seat = new Participant(3, 8, ALEX, Avatar.STAR, JOINED);

        assertEquals(new Participant(3, 8, ALEX, Avatar.HEXAGON, JOINED), seat.withAvatar(Avatar.HEXAGON));
    }

    @Test
    void changingTheAvatarNeedsAnAvatar() {
        var seat = new Participant(3, 8, ALEX, Avatar.STAR, JOINED);

        assertThrows(IllegalArgumentException.class, () -> seat.withAvatar(null));
    }
}
