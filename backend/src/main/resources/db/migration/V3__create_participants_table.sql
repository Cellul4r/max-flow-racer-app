-- LIVE-SESSION LS-2: players' seats in a session's lobby (FR-003, FR-031, FR-032, FR-034).
-- The player's account (HOST-AUTH), the seat cookie's lifetime (LS-7), and the key that
-- player attempts reference (LS-3) come with later migrations.

CREATE TABLE participants (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    session_id BIGINT NOT NULL,
    nickname TEXT NOT NULL,
    avatar TEXT NOT NULL,
    -- SHA-256 of the seat cookie's token, as hex. The token itself is never stored.
    seat_token_digest TEXT NOT NULL,
    joined_at TIMESTAMPTZ NOT NULL,
    -- Set when the host removes the player: the seat cookie stops working and the nickname is free again.
    removed_at TIMESTAMPTZ,
    CONSTRAINT participants_positive_id CHECK (id > 0),
    -- char_length counts characters like Java's code points, so an emoji counts as one.
    CONSTRAINT participants_nickname CHECK (nickname = btrim(nickname) AND char_length(nickname) BETWEEN 1 AND 15),
    CONSTRAINT participants_avatar CHECK (avatar IN
        ('CIRCLE', 'SQUARE', 'TRIANGLE', 'DIAMOND', 'PENTAGON', 'HEXAGON', 'STAR', 'CROSS')),
    CONSTRAINT participants_seat_token_digest CHECK (seat_token_digest ~ '^[0-9a-f]{64}$'),
    CONSTRAINT participants_seat_token_digest_unique UNIQUE (seat_token_digest),
    CONSTRAINT participants_removed_after_joined CHECK (removed_at IS NULL OR removed_at >= joined_at),
    -- Players' results will belong to their seat (LS-3), so a session with players is never deleted by cascade.
    CONSTRAINT participants_session_fk FOREIGN KEY (session_id)
        REFERENCES game_sessions (id) ON DELETE RESTRICT
);

-- A nickname is unique among a session's active players, ignoring case; removing a player frees it.
-- Joining locks the session row, so this index is the database's last guard, not the main check.
CREATE UNIQUE INDEX participants_active_nickname_unique
    ON participants (session_id, lower(nickname)) WHERE removed_at IS NULL;
-- Lists a session's players in join order.
CREATE INDEX participants_session_idx ON participants (session_id, joined_at, id);
