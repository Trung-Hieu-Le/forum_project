-- Optimistic locking for rows that users edit concurrently (@Version). Bulk counter updates do not touch it.
ALTER TABLE threads  ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE comments ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE topics   ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
