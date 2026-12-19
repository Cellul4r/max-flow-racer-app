package io.github.cellul4r.max_flow_racer.gameplay.presentation;

/** What the gameplay controller shares in its HTTP contract: one OpenAPI tag, so the client is generated into one folder. */
final class GameplayApi {
    static final String TAG = "gameplay";
    static final String TAG_DESCRIPTION = "Gameplay: the player's moves, history, and final answer in a round";

    private GameplayApi() {
    }
}
