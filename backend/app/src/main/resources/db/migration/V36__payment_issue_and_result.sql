CREATE TABLE payment_issue_commands (
    command_key uuid PRIMARY KEY,
    actor_id uuid NOT NULL,
    input_hash varchar(64) NOT NULL,
    payment_id uuid NOT NULL UNIQUE REFERENCES alfa_test_attempts(payment_id)
);

ALTER TABLE alfa_test_attempts ADD COLUMN result_token_hash varchar(64);
CREATE UNIQUE INDEX alfa_result_token_idx ON alfa_test_attempts(result_token_hash)
    WHERE result_token_hash IS NOT NULL;
