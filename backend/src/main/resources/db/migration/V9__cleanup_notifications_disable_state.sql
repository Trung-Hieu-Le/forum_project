-- Dead columns: never read by any feature.
alter table users
    drop column email_new_post,
    drop column email_reply,
    drop column email_mention,
    drop column browser_notifications;
alter table moderation_logs drop column metadata;

-- Disable/appeal state. disabled_by = the admin who disabled the account, or the user for a self-disable.
alter table users
    add column created_at datetime(6) not null default current_timestamp(6),
    add column disabled_by bigint null,
    add column disabled_at datetime(6) null,
    add column enable_requested_at datetime(6) null,
    add constraint fk_users_disabled_by foreign key (disabled_by) references users (id);

-- Notifications are no longer only about threads/comments: kind becomes an open string and the
-- thread link optional (e.g. an enable request has no thread).
rename table inbox_notifications to notifications;
alter table notifications rename index idx_inbox_recipient_read_created to idx_notif_recipient_read_created;
alter table notifications
    modify column kind varchar(40) not null,
    modify column thread_id bigint null;
