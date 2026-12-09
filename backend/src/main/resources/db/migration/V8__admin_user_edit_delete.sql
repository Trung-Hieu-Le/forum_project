-- Admin can anonymise ("delete") a user. Rows stay so threads, comments and the audit trail keep their foreign keys.
alter table users add column deleted_at datetime(6) null;

alter table moderation_logs modify column action enum (
    'ARCHIVE_THREAD','CHANGE_USER_ROLE','CREATE_TOPIC','DELETE_COMMENT','DELETE_THREAD','DELETE_TOPIC',
    'DISABLE_USER','ENABLE_USER','HIDE_COMMENT','HIDE_THREAD','LOCK_THREAD','SHOW_COMMENT','SHOW_THREAD',
    'UNLOCK_THREAD','UPDATE_TOPIC','UPDATE_USER','DELETE_USER'
) not null;
