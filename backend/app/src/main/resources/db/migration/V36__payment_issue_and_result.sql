CREATE TABLE payment_issue_commands (
    command_key uuid PRIMARY KEY,
    actor_id uuid NOT NULL,
    input_hash varchar(64) NOT NULL,
    payment_id uuid NOT NULL UNIQUE REFERENCES alfa_test_attempts(payment_id)
);

ALTER TABLE alfa_test_attempts ADD COLUMN result_token_hash varchar(64);
CREATE UNIQUE INDEX alfa_result_token_idx ON alfa_test_attempts(result_token_hash)
    WHERE result_token_hash IS NOT NULL;

-- Isolated deployments run Flyway and the application under different roles.
DO $permissions$
BEGIN
    IF EXISTS (SELECT FROM pg_roles WHERE rolname = 'lastochka_runtime') THEN
        GRANT SELECT, INSERT ON payment_issue_commands TO lastochka_runtime;
    END IF;
    IF EXISTS (SELECT FROM pg_roles WHERE rolname = 'lastochka_reader') THEN
        GRANT SELECT ON payment_issue_commands TO lastochka_reader;
    END IF;
END
$permissions$;
