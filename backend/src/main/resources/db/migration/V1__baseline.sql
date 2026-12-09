-- Baseline of the schema as produced by the entities before Flyway was introduced.
-- Existing databases skip this file (spring.flyway.baseline-on-migrate, baseline-version=1).

create table users (
    id bigint not null auto_increment,
    username varchar(255) not null,
    email varchar(255) not null,
    password varchar(255) not null,
    fullname varchar(255) not null,
    phone varchar(255),
    avatar varchar(255),
    role enum ('ADMIN','MODERATOR','USER') not null,
    enabled bit not null,
    token_version bigint not null,
    google_id varchar(255),
    email_verified BOOLEAN NOT NULL DEFAULT TRUE,
    email_verification_token varchar(255),
    email_verification_expiration datetime(6),
    reset_token varchar(255),
    reset_token_expiration datetime(6),
    preferred_language VARCHAR(5) NOT NULL DEFAULT 'en',
    browser_notifications bit,
    email_mention bit,
    email_new_post bit,
    email_reply bit,
    primary key (id),
    constraint uk_users_username unique (username),
    constraint uk_users_email unique (email),
    constraint uk_users_google_id unique (google_id)
) engine=InnoDB;

create table topics (
    id bigint not null auto_increment,
    name varchar(255) not null,
    description TEXT,
    icon varchar(255),
    thread_count integer not null,
    comment_count integer not null,
    created_at datetime(6) not null,
    updated_at datetime(6) not null,
    primary key (id),
    constraint uk_topics_name unique (name)
) engine=InnoDB;

create table threads (
    id bigint not null auto_increment,
    title varchar(255) not null,
    body LONGTEXT not null,
    user_id bigint not null,
    topic_id bigint not null,
    status enum ('ACTIVE','ARCHIVED','DELETED','LOCKED') not null,
    visibility enum ('PRIVATE','PUBLIC') not null,
    comment_count bigint not null,
    view_count bigint not null,
    created_at datetime(6) not null,
    updated_at datetime(6) not null,
    primary key (id),
    constraint fk_threads_user foreign key (user_id) references users (id),
    constraint fk_threads_topic foreign key (topic_id) references topics (id)
) engine=InnoDB;

create table comments (
    id bigint not null auto_increment,
    body LONGTEXT not null,
    thread_id bigint not null,
    user_id bigint not null,
    parent_comment_id bigint,
    deleted bit not null,
    visible bit not null,
    created_at datetime(6) not null,
    updated_at datetime(6) not null,
    primary key (id),
    constraint fk_comments_user foreign key (user_id) references users (id),
    constraint fk_comments_parent foreign key (parent_comment_id) references comments (id),
    constraint fk_comments_thread foreign key (thread_id) references threads (id)
) engine=InnoDB;

create table inbox_notifications (
    id bigint not null auto_increment,
    recipient_id bigint not null,
    actor_id bigint not null,
    thread_id bigint not null,
    comment_id bigint,
    kind enum ('COMMENT_REPLY','THREAD_COMMENT') not null,
    message varchar(500) not null,
    thread_title varchar(255),
    is_read bit not null,
    created_at datetime(6) not null,
    primary key (id),
    constraint fk_inbox_actor foreign key (actor_id) references users (id),
    constraint fk_inbox_recipient foreign key (recipient_id) references users (id)
) engine=InnoDB;

create index idx_inbox_recipient_read_created on inbox_notifications (recipient_id, is_read, created_at);

create table moderation_logs (
    id bigint not null auto_increment,
    actor_id bigint not null,
    action enum ('ARCHIVE_THREAD','CHANGE_USER_ROLE','CREATE_TOPIC','DELETE_COMMENT','DELETE_THREAD','DELETE_TOPIC','DISABLE_USER','ENABLE_USER','HIDE_COMMENT','HIDE_THREAD','LOCK_THREAD','SHOW_COMMENT','SHOW_THREAD','UNLOCK_THREAD','UPDATE_TOPIC') not null,
    target_type enum ('COMMENT','THREAD','TOPIC','USER') not null,
    target_id bigint not null,
    reason varchar(500),
    metadata varchar(1000),
    created_at datetime(6) not null,
    primary key (id),
    constraint fk_moderation_actor foreign key (actor_id) references users (id)
) engine=InnoDB;
