-- HOST-AUTH HA-6: links in emails, to confirm the address and to choose a new password.

-- When the owner opened a link that was sent to the address. NULL: not yet, and they can host all the same.
ALTER TABLE app_users ADD COLUMN email_confirmed_at TIMESTAMPTZ;

CREATE TABLE email_links (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL,
    purpose TEXT NOT NULL,
    -- The SHA-256 of the secret in the link. The secret itself is only in the email.
    token_digest TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    -- Used up, replaced by a newer one, or worthless after a change. The row still counts for the limit per hour.
    ended BOOLEAN NOT NULL,
    CONSTRAINT email_links_purpose CHECK (purpose IN ('NEW_PASSWORD', 'CONFIRM_EMAIL')),
    CONSTRAINT email_links_digest CHECK (token_digest ~ '^[0-9a-f]{64}$'),
    CONSTRAINT email_links_digest_unique UNIQUE (token_digest),
    CONSTRAINT email_links_time CHECK (expires_at > created_at),
    CONSTRAINT email_links_user_fk FOREIGN KEY (user_id) REFERENCES app_users (id) ON DELETE CASCADE
);

-- A newer link replaces the older one, also when two are asked for at the same moment.
CREATE UNIQUE INDEX email_links_one_open ON email_links (user_id, purpose) WHERE NOT ended;

-- An account has at most three rows of each purpose, so this finds them all.
CREATE INDEX email_links_user ON email_links (user_id, purpose);
