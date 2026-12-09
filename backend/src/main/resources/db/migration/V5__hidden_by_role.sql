-- Who hid a thread/comment, as the role of a staff member who is NOT the author.
-- NULL = hidden by its author (or not hidden). Only an equal or higher role may undo a staff hide.
ALTER TABLE threads  ADD COLUMN hidden_by_role enum ('ADMIN','MODERATOR','USER') NULL;
ALTER TABLE comments ADD COLUMN hidden_by_role enum ('ADMIN','MODERATOR','USER') NULL;
