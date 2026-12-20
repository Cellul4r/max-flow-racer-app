package io.github.cellul4r.max_flow_racer.livesession.presentation;

/**
 * What every live-session controller shares in its HTTP contract: one
 * OpenAPI tag, so the frontend client is generated into one folder, and the
 * temporary host header, which the live connection (LS-6) reads too.
 */
public final class LiveSessionApi {
    static final String TAG = "live-sessions";
    static final String TAG_DESCRIPTION = "Live sessions: launching, joining, the lobby, rounds, and results";

    public static final String OWNER_HEADER = "X-Owner-Id";
    static final String OWNER_DESCRIPTION =
            "Temporary host identifier until host authentication (FR-006) exists. Not authentication.";

    private LiveSessionApi() {
    }
}
