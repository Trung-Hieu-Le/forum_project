-- Following threads and users (doubles as the user's bookmarks). Rows die with the thread or user.
create table thread_follows (
    follower_id bigint not null,
    thread_id bigint not null,
    created_at datetime(6) not null default current_timestamp(6),
    primary key (follower_id, thread_id),
    constraint fk_thread_follows_follower foreign key (follower_id) references users (id) on delete cascade,
    constraint fk_thread_follows_thread foreign key (thread_id) references threads (id) on delete cascade
) engine=InnoDB;
create index idx_thread_follows_thread on thread_follows (thread_id, follower_id);

create table user_follows (
    follower_id bigint not null,
    followed_id bigint not null,
    created_at datetime(6) not null default current_timestamp(6),
    primary key (follower_id, followed_id),
    constraint fk_user_follows_follower foreign key (follower_id) references users (id) on delete cascade,
    constraint fk_user_follows_followed foreign key (followed_id) references users (id) on delete cascade
) engine=InnoDB;
create index idx_user_follows_followed on user_follows (followed_id, follower_id);
