-- LIVE-SESSION LS-4c: round timing, the game's end, and round points (FR-039, FR-042 to FR-048,
-- FR-077 to FR-082). Every fact is stored once: an attempt has no end time of its own, because it
-- closes when its round ends (session_rounds.ended_at). Rows saved before V5 are LOBBY or running
-- games with PENDING rounds and unscored attempts, which leave every new column NULL.

ALTER TABLE session_rounds
    -- Written when the host starts the round (RoundTiming): the countdown, the start, and the deadline.
    ADD COLUMN countdown_started_at TIMESTAMPTZ,
    ADD COLUMN started_at TIMESTAMPTZ,
    ADD COLUMN deadline_at TIMESTAMPTZ,
    -- Written when the round ends (RoundEnding).
    ADD COLUMN ended_at TIMESTAMPTZ,
    ADD COLUMN end_reason TEXT,
    -- PENDING has no times; COUNTDOWN and ACTIVE have the three start times only; ENDED has all five.
    ADD CONSTRAINT session_rounds_times_match_state CHECK (CASE state
        WHEN 'PENDING' THEN num_nonnulls(countdown_started_at, started_at, deadline_at, ended_at, end_reason) = 0
        WHEN 'ENDED' THEN num_nulls(countdown_started_at, started_at, deadline_at, ended_at, end_reason) = 0
        ELSE num_nulls(countdown_started_at, started_at, deadline_at) = 0 AND num_nonnulls(ended_at, end_reason) = 0
    END),
    ADD CONSTRAINT session_rounds_end_reason CHECK (end_reason IN ('TIME_UP', 'HOST', 'ALL_FINISHED')),
    -- The countdown's length is not fixed here, so saved rounds keep their own times if it ever changes.
    ADD CONSTRAINT session_rounds_start_after_countdown CHECK (started_at > countdown_started_at),
    -- The deadline is the start plus the frozen time limit.
    ADD CONSTRAINT session_rounds_deadline CHECK (deadline_at - started_at = time_limit_minutes * INTERVAL '1 minute'),
    -- Time up ends at the deadline; the host may end a round from its countdown on, and everyone can have
    -- finished only once it has started, both before the deadline.
    ADD CONSTRAINT session_rounds_ending_fits_reason CHECK (CASE end_reason
        WHEN 'TIME_UP' THEN ended_at = deadline_at
        WHEN 'HOST' THEN ended_at >= countdown_started_at AND ended_at < deadline_at
        WHEN 'ALL_FINISHED' THEN ended_at >= started_at AND ended_at < deadline_at
    END);

-- The deadline job (LS-4f) looks for running rounds whose deadline has passed, about once a second.
CREATE INDEX session_rounds_running_deadline_idx ON session_rounds (deadline_at)
    WHERE state IN ('COUNTDOWN', 'ACTIVE');

ALTER TABLE game_sessions
    -- When the last round ended and the game became FINISHED (FR-047).
    ADD COLUMN ended_at TIMESTAMPTZ,
    ADD CONSTRAINT game_sessions_ended_at CHECK ((state = 'FINISHED') = (ended_at IS NOT NULL)),
    ADD CONSTRAINT game_sessions_ended_after_launch CHECK (ended_at >= launched_at);

ALTER TABLE player_attempts
    -- Written when the round ends (LS-4f), with RoundScoring's points; NULL while the round runs. A live
    -- scoreboard works a finisher's points out from the round's times and the attempt's finish.
    ADD COLUMN completion_points INTEGER,
    ADD CONSTRAINT player_attempts_completion_points_range CHECK (completion_points BETWEEN 0 AND 1000),
    -- Still solving: no points yet. Timed out or ended by the host: exactly 0 (FR-080); NOT DISTINCT
    -- refuses NULL, which a plain = 0 would let through. A verified finish: none while the round runs,
    -- then its score.
    ADD CONSTRAINT player_attempts_completion_points CHECK (CASE status
        WHEN 'SOLVING' THEN completion_points IS NULL
        WHEN 'VERIFIED_FINISHED' THEN true
        ELSE completion_points IS NOT DISTINCT FROM 0
    END);
