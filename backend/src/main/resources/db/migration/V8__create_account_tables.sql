-- HOST-AUTH HA-1b: accounts and their passwords (FR-002).
-- The foreign keys from saved games to their owners come with HA-3.

CREATE TABLE app_users (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT app_users_positive_id CHECK (id > 0),
    -- One form only, so one person's email can't have two accounts. The full email rules are in Java.
    CONSTRAINT app_users_email CHECK (email = lower(btrim(email)) AND char_length(email) BETWEEN 3 AND 254),
    CONSTRAINT app_users_email_unique UNIQUE (email)
);

-- Kept apart from the account, because an account can also log in without a password (Google, HA-5).
CREATE TABLE password_credentials (
    user_id BIGINT PRIMARY KEY,
    password_hash TEXT NOT NULL,
    -- A hash starts with its method's name, such as $argon2id$, so a plain password is refused.
    CONSTRAINT password_credentials_hash CHECK (password_hash ~ '^\$[a-z0-9-]+\$[^[:space:]]+$'),
    CONSTRAINT password_credentials_user_fk FOREIGN KEY (user_id) REFERENCES app_users (id) ON DELETE CASCADE
);

-- Until now an owner was only a number from the X-Owner-Id header. Each number in use gets an account, so
-- nobody who registers receives an ID that already owns games. These accounts have no password, and an
-- .invalid address never receives email. A database without games gets none.
INSERT INTO app_users (id, email, created_at) OVERRIDING SYSTEM VALUE
SELECT owner_id, 'owner-' || owner_id || '@dev.invalid', CURRENT_TIMESTAMP
FROM (SELECT owner_user_id FROM graph_problems
      UNION SELECT owner_user_id FROM game_configurations
      UNION SELECT host_user_id FROM game_sessions) AS owners (owner_id);

-- New accounts continue after the highest reserved ID. Without any, max is NULL and the counter stays at 1.
SELECT setval(pg_get_serial_sequence('app_users', 'id'), (SELECT max(id) FROM app_users));
