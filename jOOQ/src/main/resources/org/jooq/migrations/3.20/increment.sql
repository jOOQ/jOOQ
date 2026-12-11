-- jOOQ 3.20 added the NOT NULL column MIGRATED_TO_MESSAGE, which requires a value for existing rows
alter table "JOOQ_MIGRATION_HISTORY" add "MIGRATED_TO_MESSAGE" clob default '' not null;
alter table "JOOQ_MIGRATION_HISTORY" alter "MIGRATED_TO_MESSAGE" drop default;
