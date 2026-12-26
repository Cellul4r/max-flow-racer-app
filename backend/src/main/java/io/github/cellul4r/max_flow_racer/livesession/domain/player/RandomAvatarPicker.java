package io.github.cellul4r.max_flow_racer.livesession.domain.player;

import java.util.random.RandomGenerator;

/** Picks each avatar with equal chance; two players may get the same one. */
public final class RandomAvatarPicker implements AvatarPicker {
    private static final Avatar[] AVATARS = Avatar.values();

    private final RandomGenerator random;

    public RandomAvatarPicker(RandomGenerator random) {
        if (random == null) {
            throw new IllegalArgumentException("Random source must not be null");
        }
        this.random = random;
    }

    @Override
    public Avatar next() {
        return AVATARS[random.nextInt(AVATARS.length)];
    }
}
