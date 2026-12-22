package io.github.cellul4r.max_flow_racer.livesession.domain.player;

/** Picks the avatar a player gets when joining. */
public interface AvatarPicker {

    Avatar next();
}
