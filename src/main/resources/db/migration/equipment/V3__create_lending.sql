-- lending module: lendable copy of the ledger (kept in sync by asset events) and reservations.
create table lending_asset (
    asset_id     uuid         primary key,
    asset_number varchar(30)  not null,
    name         varchar(100) not null,
    category     varchar(30)  not null,
    location     varchar(100) not null,
    active       boolean      not null,
    updated_at   timestamptz  not null
);

create table lending_reservation (
    reservation_id   uuid         primary key,
    asset_id         uuid         not null references lending_asset (asset_id),
    requester_id     uuid         not null,
    start_date       date         not null,
    end_date         date         not null,
    purpose          varchar(200) not null,
    status           varchar(20)  not null,
    decided_by       uuid,
    decided_at       timestamptz,
    decision_comment varchar(500),
    lent_by          uuid,
    lent_at          timestamptz,
    returned_by      uuid,
    returned_at      timestamptz,
    cancelled_by     uuid,
    cancelled_at     timestamptz,
    cancel_reason    varchar(200),
    created_at       timestamptz  not null,
    updated_at       timestamptz  not null,
    version          bigint       not null,
    constraint lending_reservation_period_ck check (end_date >= start_date),
    constraint lending_reservation_status_ck
        check (status in ('REQUESTED', 'APPROVED', 'REJECTED', 'CANCELLED', 'LENT', 'RETURNED'))
);

create index lending_reservation_asset_status_idx on lending_reservation (asset_id, status, start_date);
create index lending_reservation_requester_idx on lending_reservation (requester_id, created_at);
create index lending_reservation_status_idx on lending_reservation (status, start_date);
