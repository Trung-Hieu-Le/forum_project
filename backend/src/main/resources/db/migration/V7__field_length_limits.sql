-- Column lengths follow the value rules declared on the entities (User, Topic).
-- Existing data already satisfies them: the request DTOs enforced the same or tighter limits.
alter table users  modify column username varchar(30)  not null;
alter table users  modify column fullname varchar(100) not null;
alter table topics modify column name     varchar(100) not null;
alter table topics modify column icon     varchar(50);
