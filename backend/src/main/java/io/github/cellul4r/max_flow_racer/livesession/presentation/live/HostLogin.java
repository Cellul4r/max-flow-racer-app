package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

/** The login that a browser had when it opened a live connection (HOST-AUTH HA-4): whose it is, and its own ID. */
record HostLogin(long accountId, String loginId) {
}
