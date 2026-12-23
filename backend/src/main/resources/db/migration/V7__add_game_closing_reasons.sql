-- LIVE-SESSION LS-8b: two more reasons a game finishes before its last round. ENDED_BY_HOST: its host
-- ended it (FR-101). OPEN_TOO_LONG: no round started for the domain's limit (GameSession.IDLE_LIMIT),
-- so a forgotten game gives its join code back. As in V6, the length itself is not stored here, and
-- GameSession checks that the reason fits the rounds when a game is loaded.

ALTER TABLE game_sessions
    DROP CONSTRAINT game_sessions_end_reason,
    ADD CONSTRAINT game_sessions_end_reason
        CHECK (end_reason IN ('COMPLETED', 'HOST_LEFT', 'ENDED_BY_HOST', 'OPEN_TOO_LONG'));

-- The closing job looks for games that wait for a round to start, about once a second.
CREATE INDEX game_sessions_waiting_idx ON game_sessions (launched_at)
    WHERE state IN ('LOBBY', 'BETWEEN_ROUNDS');
