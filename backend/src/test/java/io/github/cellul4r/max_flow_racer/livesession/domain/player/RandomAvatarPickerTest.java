package io.github.cellul4r.max_flow_racer.livesession.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.random.RandomGenerator;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** A new player gets one of the 8 provided avatars at random (FR-003). */
class RandomAvatarPickerTest {

    @Test
    void offersExactlyTheEightGeometricAvatars() {
        assertEquals(List.of(Avatar.CIRCLE, Avatar.SQUARE, Avatar.TRIANGLE, Avatar.DIAMOND, Avatar.PENTAGON,
                Avatar.HEXAGON, Avatar.STAR, Avatar.CROSS), List.of(Avatar.values()));
    }

    /** Every avatar can be picked: draw n gives the n-th avatar. */
    @ParameterizedTest
    @EnumSource(Avatar.class)
    void picksTheAvatarAtTheDrawnPosition(Avatar avatar) {
        var picker = new RandomAvatarPicker(drawing(avatar.ordinal()));
        // the picker should return the avatar at the drawn position
        assertEquals(avatar, picker.next());
    }

    @Test
    void rejectsAMissingRandomSource() {
        // RandomAvatarPicker should require a random source, i.e. no nulls
        assertThrows(IllegalArgumentException.class, () -> new RandomAvatarPicker(null));
    }

    /** Returns {@code value} for a draw below 8 and fails on any other kind of draw. */
    private static RandomGenerator drawing(int value) {
        return new RandomGenerator() {
            @Override
            public int nextInt(int bound) {
                assertEquals(8, bound);
                return value;
            }

            @Override
            public long nextLong() {
                throw new UnsupportedOperationException("Only nextInt(bound) is expected");
            }
        };
    }
}
