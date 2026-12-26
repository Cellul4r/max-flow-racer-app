package io.github.cellul4r.max_flow_racer.livesession.application.support;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.AvatarPicker;

/** Hands out the given avatars in order, then STAR for every later join. */
public final class ScriptedAvatarPicker implements AvatarPicker {
    private final Deque<Avatar> avatars;

    public ScriptedAvatarPicker(Avatar... avatars) {
        this.avatars = new ArrayDeque<>(List.of(avatars));
    }

    @Override
    public Avatar next() {
        return avatars.isEmpty() ? Avatar.STAR : avatars.removeFirst();
    }
}
