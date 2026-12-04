-- LIVE-SESSION LS-1: launched sessions and their frozen rounds (FR-016, FR-018, FR-030).
-- Round timing (LS-4) and host recovery (LS-7) columns come with later migrations.

CREATE TABLE game_sessions (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    -- NULL once the source configuration is deleted; the session and its rounds stay.
    source_configuration_id BIGINT,
    -- The temporary X-Owner-Id until HOST-AUTH adds a foreign key to the user table.
    host_user_id BIGINT NOT NULL,
    -- Text, never a number, so a leading 0 is kept (a 6-digit PIN like Kahoot's).
    join_code TEXT NOT NULL,
    title TEXT NOT NULL,
    description TEXT,
    difficulty TEXT NOT NULL,
    mode TEXT NOT NULL,
    penalties_enabled BOOLEAN NOT NULL,
    spectating_enabled BOOLEAN NOT NULL,
    state TEXT NOT NULL,
    launched_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT game_sessions_positive_id CHECK (id > 0),
    CONSTRAINT game_sessions_positive_host CHECK (host_user_id > 0),
    CONSTRAINT game_sessions_join_code CHECK (join_code ~ '^[0-9]{6}$'),
    CONSTRAINT game_sessions_title CHECK (btrim(title) <> ''),
    CONSTRAINT game_sessions_difficulty CHECK (difficulty IN ('EASY', 'MEDIUM', 'HARD')),
    CONSTRAINT game_sessions_mode CHECK (mode IN ('GUIDED', 'CHALLENGE')),
    CONSTRAINT game_sessions_penalties CHECK (mode = 'CHALLENGE' OR NOT penalties_enabled),
    CONSTRAINT game_sessions_state CHECK (state IN ('LOBBY', 'IN_ROUND', 'BETWEEN_ROUNDS', 'FINISHED')),
    CONSTRAINT game_sessions_source_fk FOREIGN KEY (source_configuration_id)
        REFERENCES game_configurations (id) ON DELETE SET NULL
);

-- A join code is unique among unfinished sessions only; a FINISHED session frees its code for reuse.
CREATE UNIQUE INDEX game_sessions_open_join_code_unique ON game_sessions (join_code) WHERE state <> 'FINISHED';
CREATE INDEX game_sessions_host_idx ON game_sessions (host_user_id);
-- Lets deleting a configuration find its sessions to set their source to NULL.
CREATE INDEX game_sessions_source_idx ON game_sessions (source_configuration_id);

CREATE TABLE session_rounds (
    -- Its own ID, because player attempts will reference a round (LS-3).
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    session_id BIGINT NOT NULL,
    round_number INTEGER NOT NULL,
    problem_id BIGINT NOT NULL,
    time_limit_minutes INTEGER NOT NULL,
    state TEXT NOT NULL,
    CONSTRAINT session_rounds_positive_id CHECK (id > 0),
    CONSTRAINT session_rounds_number CHECK (round_number BETWEEN 1 AND 3),
    CONSTRAINT session_rounds_time_limit CHECK (time_limit_minutes > 0),
    CONSTRAINT session_rounds_state CHECK (state IN ('PENDING', 'COUNTDOWN', 'ACTIVE', 'ENDED')),
    CONSTRAINT session_rounds_number_unique UNIQUE (session_id, round_number),
    -- Completed results must survive (FR-108), so a session with rounds is never deleted by cascade.
    CONSTRAINT session_rounds_session_fk FOREIGN KEY (session_id)
        REFERENCES game_sessions (id) ON DELETE RESTRICT,
    -- A frozen problem cannot disappear from under a session (FR-018, FR-027).
    CONSTRAINT session_rounds_problem_fk FOREIGN KEY (problem_id)
        REFERENCES graph_problems (id) ON DELETE RESTRICT
);

CREATE INDEX session_rounds_problem_idx ON session_rounds (problem_id);
