-- HOST-AUTH HA-5: which account a person at Google opens.

CREATE TABLE google_logins (
    -- The account's ID, so an account has at most one Google login.
    user_id BIGINT PRIMARY KEY,
    -- Google's own number for the person ("sub"). Not the email: that can change, or go to somebody else.
    google_id TEXT NOT NULL,
    CONSTRAINT google_logins_id CHECK (char_length(google_id) BETWEEN 1 AND 255),
    CONSTRAINT google_logins_id_unique UNIQUE (google_id),
    CONSTRAINT google_logins_user_fk FOREIGN KEY (user_id) REFERENCES app_users (id) ON DELETE CASCADE
);
