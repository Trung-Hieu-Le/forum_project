-- Indexes for the hot read paths. Before this, threads and comments only had the indexes MySQL creates for
-- foreign keys, so every feed page filtered by status and sorted by created_at with a full scan + filesort.

-- Home feed: WHERE status IN (...) ORDER BY created_at DESC (the visibility/author OR is filtered on the narrowed rows).
CREATE INDEX idx_threads_status_created ON threads (status, created_at);
-- Topic page: WHERE topic_id = ? AND status IN (...) ORDER BY created_at DESC.
CREATE INDEX idx_threads_topic_status_created ON threads (topic_id, status, created_at);
-- Profile page: WHERE user_id = ? AND status IN (...) ORDER BY created_at DESC.
CREATE INDEX idx_threads_user_status_created ON threads (user_id, status, created_at);
-- Thread page: WHERE thread_id = ? AND deleted = false AND parent_comment_id IS NULL ORDER BY created_at.
CREATE INDEX idx_comments_thread_deleted_parent_created ON comments (thread_id, deleted, parent_comment_id, created_at);
