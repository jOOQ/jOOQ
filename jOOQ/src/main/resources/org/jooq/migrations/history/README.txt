Versions of the jOOQ Migrations history table (JOOQ_MIGRATION_HISTORY).

Each directory is named after the first jOOQ version that created the table in
this shape, and contains:

- schema.sql: The table, as created by that version (ContentType.SCHEMA).
- increment.sql (optional): Explicit statements to upgrade from the previous
  version (ContentType.INCREMENT), e.g. to provide values for existing rows of
  new NOT NULL columns.

History tables of previous versions are upgraded by running an unrecorded
migration through these versions (see HistoryUpgrade). Whenever the
org.jooq.impl.History definition changes, add a new version here, and add it to
HistoryUpgrade.VERSIONS. HistoryUpgradeTest enforces this.
