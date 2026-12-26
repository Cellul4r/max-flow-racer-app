-- HOST-AUTH HA-3: the owner of a problem, a saved game or a live game is an account (FR-006).

-- An owner who still has none gets a placeholder account, as in V8: no password, and an .invalid address never
-- receives email. Only a development backend can have them, because the X-Owner-Id header took any number.
INSERT INTO app_users (id, email, created_at) OVERRIDING SYSTEM VALUE
SELECT owner_id, 'owner-' || owner_id || '@dev.invalid', CURRENT_TIMESTAMP
FROM (SELECT owner_user_id FROM graph_problems
      UNION SELECT owner_user_id FROM game_configurations
      UNION SELECT host_user_id FROM game_sessions) AS owners (owner_id)
WHERE NOT EXISTS (SELECT 1 FROM app_users WHERE id = owner_id);

-- New accounts continue after the highest ID. The counter never goes back, so no number is given twice, and
-- without any account it stays at 1.
SELECT setval(pg_get_serial_sequence('app_users', 'id'), max(id))
FROM app_users
HAVING max(id) >= (SELECT last_value FROM app_users_id_seq);

-- An account that owns something can't be deleted.
ALTER TABLE graph_problems
    ADD CONSTRAINT graph_problems_owner_fk FOREIGN KEY (owner_user_id) REFERENCES app_users (id);
ALTER TABLE game_configurations
    ADD CONSTRAINT game_configurations_owner_fk FOREIGN KEY (owner_user_id) REFERENCES app_users (id);
ALTER TABLE game_sessions
    ADD CONSTRAINT game_sessions_host_fk FOREIGN KEY (host_user_id) REFERENCES app_users (id);
