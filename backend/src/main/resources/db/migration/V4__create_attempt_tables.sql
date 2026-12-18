-- LIVE-SESSION LS-3c: players' attempts, their moves, and their accepted actions
-- (FR-110, FR-111, NFR-015, NFR-016, NFR-017). Every fact is stored once:
-- - a step keeps its move as typed but no snapshot; loading rebuilds each snapshot from the moves;
-- - a final answer is one attempt_commands row (what was sent and the verdict), with no table of its own;
-- - a command keeps a payload only when its other rows do not already hold it (MoveToStep's target,
--   a final answer); a Submit's move is its step row, linked by client_action_id.
-- The round result columns (points, end time) come with LS-4.

-- Targets for the composite keys below, so an attempt's round and player are from the same game.
ALTER TABLE session_rounds ADD CONSTRAINT session_rounds_session_id_unique UNIQUE (session_id, id);
ALTER TABLE participants ADD CONSTRAINT participants_session_id_unique UNIQUE (session_id, id);

CREATE TABLE player_attempts (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    session_id BIGINT NOT NULL,
    round_id BIGINT NOT NULL,
    participant_id BIGINT NOT NULL,
    -- Goes up by one on every accepted action; an attempt is saved only after its first one.
    attempt_revision BIGINT NOT NULL,
    -- Where the player is now and the furthest step on the visible line; NULL = Start (G0).
    head_step_number INTEGER,
    tail_step_number INTEGER,
    status TEXT NOT NULL,
    incorrect_final_submissions INTEGER NOT NULL,
    verified_finished_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT player_attempts_positive_id CHECK (id > 0),
    CONSTRAINT player_attempts_revision CHECK (attempt_revision >= 1),
    CONSTRAINT player_attempts_incorrect_final_submissions CHECK (incorrect_final_submissions >= 0),
    CONSTRAINT player_attempts_status CHECK (status IN ('SOLVING', 'VERIFIED_FINISHED', 'TIMEOUT', 'ENDED_BY_HOST')),
    -- Only a verified finish has a finish time, and it always has one.
    CONSTRAINT player_attempts_finished_at CHECK ((status = 'VERIFIED_FINISHED') = (verified_finished_at IS NOT NULL)),
    -- The head is on the line Start -> tail, so a head past Start needs a tail.
    CONSTRAINT player_attempts_head_needs_tail CHECK (head_step_number IS NULL OR tail_step_number IS NOT NULL),
    CONSTRAINT player_attempts_updated_after_created CHECK (updated_at >= created_at),
    -- One attempt per player per round; two first actions racing get one row, and the other save fails.
    CONSTRAINT player_attempts_round_participant_unique UNIQUE (round_id, participant_id),
    -- Results must survive (FR-108), so rounds and players with attempts are never deleted by cascade.
    CONSTRAINT player_attempts_round_fk FOREIGN KEY (session_id, round_id)
        REFERENCES session_rounds (session_id, id) ON DELETE RESTRICT,
    CONSTRAINT player_attempts_participant_fk FOREIGN KEY (session_id, participant_id)
        REFERENCES participants (session_id, id) ON DELETE RESTRICT
);

-- Steps are insert-only, abandoned ones included (NFR-017).
CREATE TABLE augmentation_steps (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    attempt_id BIGINT NOT NULL,
    -- The domain's StepId: 1, 2, 3... in creation order within the attempt.
    step_number INTEGER NOT NULL,
    -- The step it followed; NULL = Start.
    parent_step_number INTEGER,
    -- The Submit command that made this step.
    client_action_id UUID NOT NULL,
    -- The move exactly as typed: residual edges in path order, and only the edges the player edited.
    path JSONB NOT NULL,
    bottleneck INTEGER NOT NULL,
    edits JSONB NOT NULL,
    CONSTRAINT augmentation_steps_positive_id CHECK (id > 0),
    CONSTRAINT augmentation_steps_step_number CHECK (step_number > 0),
    CONSTRAINT augmentation_steps_parent_earlier CHECK (
        parent_step_number IS NULL OR (parent_step_number > 0 AND parent_step_number < step_number)),
    -- MoveLimits.MAX_ENTERED_VALUE.
    CONSTRAINT augmentation_steps_bottleneck CHECK (bottleneck BETWEEN 1 AND 9999),
    -- CASE, because Postgres may evaluate both sides of an AND and jsonb_array_length fails on a non-array.
    CONSTRAINT augmentation_steps_path CHECK (
        CASE WHEN jsonb_typeof(path) = 'array' THEN jsonb_array_length(path) > 0 ELSE false END),
    CONSTRAINT augmentation_steps_edits CHECK (jsonb_typeof(edits) = 'array'),
    CONSTRAINT augmentation_steps_number_unique UNIQUE (attempt_id, step_number),
    CONSTRAINT augmentation_steps_action_unique UNIQUE (attempt_id, client_action_id),
    CONSTRAINT augmentation_steps_attempt_fk FOREIGN KEY (attempt_id)
        REFERENCES player_attempts (id) ON DELETE RESTRICT,
    CONSTRAINT augmentation_steps_parent_fk FOREIGN KEY (attempt_id, parent_step_number)
        REFERENCES augmentation_steps (attempt_id, step_number) ON DELETE RESTRICT
);

-- One row per accepted action, kept so a retry gets the same reply (FR-111, NFR-012). Rejected
-- actions are not recorded. Insert-only.
CREATE TABLE attempt_commands (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    attempt_id BIGINT NOT NULL,
    -- Made by the browser before the server answers, so the one UUID column.
    client_action_id UUID NOT NULL,
    command_type TEXT NOT NULL,
    expected_revision BIGINT NOT NULL,
    -- Also the reply's revision.
    resulting_revision BIGINT NOT NULL,
    -- Only what no other row holds: MoveToStep's {"target"} (null = Start) and a final answer's
    -- {"expectedHead", "maxFlow", "sourceSide", "cutEdges"}.
    command_payload JSONB,
    -- A history action's reply: where the player is afterwards; NULL = Start.
    reply_head_step_number INTEGER,
    -- A final answer's reply: the status afterwards and the first part that failed (NULL when correct).
    final_status TEXT,
    failed_part TEXT,
    accepted_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT attempt_commands_positive_id CHECK (id > 0),
    CONSTRAINT attempt_commands_type CHECK (command_type IN
        ('SUBMIT_AUGMENTATION', 'UNDO', 'REDO', 'MOVE_TO_STEP', 'RESTART', 'SUBMIT_FINAL_ANSWER')),
    CONSTRAINT attempt_commands_expected_revision CHECK (expected_revision >= 0),
    -- An action is accepted only at the revision the player saw, and moves it on by one.
    CONSTRAINT attempt_commands_resulting_revision CHECK (resulting_revision = expected_revision + 1),
    CONSTRAINT attempt_commands_payload CHECK (
        (command_type IN ('MOVE_TO_STEP', 'SUBMIT_FINAL_ANSWER')) = (command_payload IS NOT NULL)
        AND (command_payload IS NULL OR jsonb_typeof(command_payload) = 'object')),
    CONSTRAINT attempt_commands_final_status CHECK (final_status IN ('SOLVING', 'VERIFIED_FINISHED')),
    CONSTRAINT attempt_commands_failed_part CHECK (failed_part IN ('MOVES', 'FLOW', 'CUT')),
    -- A final answer is answered with a verdict, every other action with a position.
    CONSTRAINT attempt_commands_reply CHECK (
        CASE WHEN command_type = 'SUBMIT_FINAL_ANSWER'
            THEN final_status IS NOT NULL AND reply_head_step_number IS NULL
            ELSE final_status IS NULL AND failed_part IS NULL END),
    -- A verified finish names no failing part; a wrong answer names one.
    CONSTRAINT attempt_commands_verdict CHECK (
        final_status IS NULL OR (failed_part IS NULL) = (final_status = 'VERIFIED_FINISHED')),
    CONSTRAINT attempt_commands_action_unique UNIQUE (attempt_id, client_action_id),
    CONSTRAINT attempt_commands_revision_unique UNIQUE (attempt_id, resulting_revision),
    CONSTRAINT attempt_commands_attempt_fk FOREIGN KEY (attempt_id)
        REFERENCES player_attempts (id) ON DELETE RESTRICT
);

-- Keys between the three tables are checked at commit, because one save writes the attempt, its new
-- command, and its new step together, and each points at another.
ALTER TABLE player_attempts
    ADD CONSTRAINT player_attempts_head_fk FOREIGN KEY (id, head_step_number)
        REFERENCES augmentation_steps (attempt_id, step_number) DEFERRABLE INITIALLY DEFERRED,
    ADD CONSTRAINT player_attempts_tail_fk FOREIGN KEY (id, tail_step_number)
        REFERENCES augmentation_steps (attempt_id, step_number) DEFERRABLE INITIALLY DEFERRED;
ALTER TABLE augmentation_steps
    ADD CONSTRAINT augmentation_steps_command_fk FOREIGN KEY (attempt_id, client_action_id)
        REFERENCES attempt_commands (attempt_id, client_action_id) ON DELETE RESTRICT DEFERRABLE INITIALLY DEFERRED;
ALTER TABLE attempt_commands
    ADD CONSTRAINT attempt_commands_reply_head_fk FOREIGN KEY (attempt_id, reply_head_step_number)
        REFERENCES augmentation_steps (attempt_id, step_number) DEFERRABLE INITIALLY DEFERRED;
