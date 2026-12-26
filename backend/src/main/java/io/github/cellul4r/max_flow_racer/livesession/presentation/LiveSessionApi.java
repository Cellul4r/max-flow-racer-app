package io.github.cellul4r.max_flow_racer.livesession.presentation;

/**
 * What every live-session controller shares in its HTTP contract: one
 * OpenAPI tag, so the frontend client is generated into one folder.
 */
final class LiveSessionApi {
    static final String TAG = "live-sessions";
    static final String TAG_DESCRIPTION = "Live sessions: launching, joining, the lobby, rounds, and results";

    private LiveSessionApi() {
    }
}
