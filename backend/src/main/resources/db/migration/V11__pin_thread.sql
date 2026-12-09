-- One pinned thread per topic: pin_slot holds the topic id while pinned (NULL otherwise) and is unique,
-- so MySQL rejects a second pin in the same topic even under a race.
alter table threads
    add column pinned bit not null default 0,
    add column pin_slot bigint generated always as (if(pinned = 1, topic_id, null)) stored,
    add unique index uk_threads_pin_slot (pin_slot);

alter table moderation_logs modify column action enum (
    'ARCHIVE_THREAD','CHANGE_USER_ROLE','CREATE_TOPIC','DELETE_COMMENT','DELETE_THREAD','DELETE_TOPIC',
    'DISABLE_USER','ENABLE_USER','HIDE_COMMENT','HIDE_THREAD','LOCK_THREAD','SHOW_COMMENT','SHOW_THREAD',
    'UNLOCK_THREAD','UPDATE_TOPIC','UPDATE_USER','DELETE_USER','PIN_THREAD','UNPIN_THREAD'
) not null;
