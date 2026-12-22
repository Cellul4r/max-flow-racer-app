-- LIVE-SESSION LS-7b: when the host left and why a game finished (FR-104 to FR-109). Only the moment
-- the host's last live connection closed is stored; the 2-minute grace and the 5-minute suspension are
-- worked out from it in the domain (HostAbsence), so saved rows keep working if those lengths change.
-- Whether the end reason fits the rounds (HOST_LEFT only with rounds never started) spans rows, so
-- GameSession checks it when a game is loaded. Rows saved before V6 have their host present; games
-- already FINISHED played their last round, so they are COMPLETED.

ALTER TABLE game_sessions
    -- Set when the host's last live connection closes, cleared when they connect again (LS-7c).
    ADD COLUMN host_disconnected_at TIMESTAMPTZ,
    -- Why the game finished: its last round ended, or it closed because its host never came back.
    ADD COLUMN end_reason TEXT;

UPDATE game_sessions SET end_reason = 'COMPLETED' WHERE state = 'FINISHED';

ALTER TABLE game_sessions
    ADD CONSTRAINT game_sessions_end_reason CHECK (end_reason IN ('COMPLETED', 'HOST_LEFT')),
    ADD CONSTRAINT game_sessions_end_reason_when_finished CHECK ((state = 'FINISHED') = (end_reason IS NOT NULL)),
    -- A game closes for its host only after they left; it never cuts a running round short, so the
    -- closing can come well after the grace and suspension, but never before the host left.
    ADD CONSTRAINT game_sessions_host_left_after_disconnect CHECK (end_reason <> 'HOST_LEFT'
        OR (host_disconnected_at IS NOT NULL AND ended_at >= host_disconnected_at)),
    ADD CONSTRAINT game_sessions_disconnected_after_launch CHECK (host_disconnected_at >= launched_at);

-- The closing job (LS-7d) looks for unfinished games whose host is away, about once a second.
CREATE INDEX game_sessions_host_away_idx ON game_sessions (host_disconnected_at)
    WHERE state <> 'FINISHED' AND host_disconnected_at IS NOT NULL;
