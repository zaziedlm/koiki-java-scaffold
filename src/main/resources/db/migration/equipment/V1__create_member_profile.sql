-- member module: application-owned directory of Framework users (display name, searchable email copy).
create table member_profile (
    user_id      uuid         primary key,
    email        varchar(320) not null,
    display_name varchar(100) not null,
    created_at   timestamptz  not null,
    updated_at   timestamptz  not null,
    version      bigint       not null
);

create index member_profile_display_name_idx on member_profile (display_name);
