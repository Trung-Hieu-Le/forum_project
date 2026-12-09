-- Transactional outbox: domain events are written in the same transaction as the change and relayed to Kafka.
create table outbox_events (
    id bigint not null auto_increment,
    topic varchar(100) not null,
    event_key varchar(100) not null,
    event_type varchar(200) not null,
    payload text not null,
    status enum ('PENDING','SENT','FAILED') not null,
    attempts int not null,
    next_attempt_at datetime(6) not null,
    created_at datetime(6) not null,
    sent_at datetime(6),
    last_error varchar(500),
    primary key (id)
) engine=InnoDB;

create index idx_outbox_pending on outbox_events (status, next_attempt_at, id);
