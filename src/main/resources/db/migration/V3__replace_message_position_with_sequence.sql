ALTER TABLE messages
    DROP COLUMN position,
    ADD COLUMN sequence bigint GENERATED ALWAYS AS IDENTITY;
