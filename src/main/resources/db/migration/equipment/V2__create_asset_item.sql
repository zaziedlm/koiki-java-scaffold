-- asset module: equipment ledger, one row per physical item.
create table asset_item (
    asset_id     uuid         primary key,
    asset_number varchar(30)  not null,
    name         varchar(100) not null,
    category     varchar(30)  not null,
    location     varchar(100) not null,
    note         varchar(500),
    status       varchar(20)  not null,
    retired_at   timestamptz,
    created_at   timestamptz  not null,
    updated_at   timestamptz  not null,
    version      bigint       not null,
    constraint asset_item_number_uk unique (asset_number),
    constraint asset_item_status_ck check (status in ('ACTIVE', 'RETIRED')),
    constraint asset_item_retired_ck check ((status = 'RETIRED') = (retired_at is not null))
);

create index asset_item_status_category_idx on asset_item (status, category);
