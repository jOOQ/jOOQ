/*
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *  https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Other licenses:
 * -----------------------------------------------------------------------------
 * Commercial licenses for this work are available. These replace the above
 * Apache-2.0 license and offer limited warranties, support, maintenance, and
 * commercial database integrations.
 *
 * For more information, please visit: https://www.jooq.org/legal/licensing
 *
 *
 *
 *
 *
 *
 *
 *
 *
 *
 *
 *
 *
 *
 *
 *
 */
package org.jooq.impl;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.inline;
import static org.jooq.impl.DSL.name;
import static org.jooq.impl.DSL.table;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.UUID;

import org.jooq.Configuration;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.Record2;
import org.jooq.Table;
import org.jooq.exception.DataMigrationException;
import org.jooq.exception.DataMigrationVerificationException;
import org.jooq.exception.IntegrityConstraintViolationException;
import org.jooq.tools.JooqLogger;

/**
 * [#20811] A pessimistic lock that prevents concurrent migrations.
 * <p>
 * The lock is implemented with a <code>JOOQ_MIGRATION_LOCK</code> table in
 * the history schema, which can contain at most one row. A migration acquires
 * the lock by inserting that row in its own, committed transaction, and
 * releases it by deleting the row. This works in all dialects, including those
 * without transactional DDL.
 *
 * @author Lukas Eder
 */
final class MigrationLock {

    private static final JooqLogger       log       = JooqLogger.getLogger(MigrationLock.class);

    static final Table<Record>            LOCK      = table(name("JOOQ_MIGRATION_LOCK"));
    static final Field<Integer>           ID        = field(name("ID"), SQLDataType.INTEGER.nullable(false));
    static final Field<Timestamp>         LOCKED_AT = field(name("LOCKED_AT"), SQLDataType.TIMESTAMP(6).nullable(false));
    static final Field<String>            LOCKED_BY = field(name("LOCKED_BY"), SQLDataType.VARCHAR(255).nullable(false));

    /**
     * The lock held by the current thread, if any, to make the lock reentrant.
     */
    private static final ThreadLocal<String> HELD   = new ThreadLocal<>();

    /**
     * [#9506] The internal flag muting the {@link org.jooq.tools.LoggerListener}'s
     * logging of expected exceptions.
     */
    private static final String           MUTE      = "org.jooq.tools.LoggerListener.exception.mute";

    private MigrationLock() {}

    /**
     * Run an action while holding the migration lock.
     *
     * @param ctx The history context, in whose schema the lock table resides.
     */
    static final void withLock(DSLContext ctx, Runnable action) {
        if (HELD.get() != null) {
            action.run();
            return;
        }

        String holder = acquire(ctx);
        HELD.set(holder);

        try {
            action.run();
        }
        finally {
            HELD.remove();
            release(ctx, holder);
        }
    }

    private static final String acquire(DSLContext ctx) {
        createTableIfNotExists(ctx);

        String holder = holder();
        // [#20829] Report the effective timeout, not the raw setting, which may be null
        Integer setting = ctx.settings().getMigrationLockTimeout();
        int timeout = setting == null ? 60 : Math.max(0, setting);
        long deadline = System.currentTimeMillis() + 1000L * timeout;
        boolean logged = false;
        DSLContext muted = muted(ctx);

        for (;;) {
            try {

                // [#20811] A constraint violation is expected here when the lock is held by
                //          another migration, so don't let the LoggerListener log it.
                muted.transaction(c -> c.dsl()
                    .insertInto(LOCK)
                    .columns(ID, LOCKED_AT, LOCKED_BY)
                    .values(1, new Timestamp(ctx.configuration().clock().millis()), holder)
                    .execute()
                );

                if (log.isDebugEnabled())
                    log.debug("Acquired migration lock", holder);

                return holder;
            }
            catch (RuntimeException e) {
                if (!isIntegrityConstraintViolation(e))
                    throw e;
            }

            // Another migration holds the lock
            Record2<String, Timestamp> current = ctx.select(LOCKED_BY, LOCKED_AT).from(LOCK).where(ID.eq(inline(1))).fetchOne();

            // The lock was released in the meantime
            if (current == null) {
                if (log.isDebugEnabled())
                    log.debug("Migration lock could not be acquired, but was released in the meantime. Retrying", holder);

                continue;
            }

            long remaining = deadline - System.currentTimeMillis();

            if (remaining <= 0)
                throw new DataMigrationVerificationException(
                    """
                    Could not acquire the migration lock within {timeout} seconds, as it is held by another migration:
                    - Locked by: {by}
                    - Locked at: {at}

                    If no other migration is running, the lock may be stale, e.g. after a migration process crashed.
                    In that case, release the lock with any of:

                    - The Migrations.releaseLock() API: ctx.migrations().releaseLock()
                    - The jooq-migrations:releaseLock Maven goal
                    - Manually: DELETE FROM {table};

                    The timeout can be configured with Settings.migrationLockTimeout (Maven: jooq.migrate.lockTimeout).
                    """.replace("{timeout}", "" + timeout)
                       .replace("{by}", current.value1())
                       .replace("{at}", "" + current.value2())
                       .replace("{table}", ctx.render(LOCK))
                );

            if (log.isDebugEnabled())
                log.debug("Migration lock could not be acquired", "Held by " + current.value1() + " since " + current.value2() + ". Retrying for at most " + remaining + "ms");

            if (!logged && log.isInfoEnabled()) {
                log.info("Waiting for migration lock held by " + current.value1() + " since " + current.value2());
                logged = true;
            }

            try {
                Thread.sleep(Math.min(500L, remaining));
            }
            catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new DataMigrationException("Interrupted while waiting for the migration lock", e);
            }
        }
    }

    private static final void release(DSLContext ctx, String holder) {
        try {

            // [#20811] The lock table may have been dropped in the meantime, so don't let the
            //          LoggerListener log the resulting exception, which is handled below.
            muted(ctx).transaction(c -> c.dsl().deleteFrom(LOCK).where(ID.eq(inline(1))).and(LOCKED_BY.eq(holder)).execute());

            if (log.isDebugEnabled())
                log.debug("Released migration lock", holder);
        }
        catch (RuntimeException e) {
            if (!exists(ctx)) {
                if (log.isDebugEnabled())
                    log.debug("Migration lock table " + ctx.render(LOCK) + " doesn't exist anymore. Nothing to release", holder);

                return;
            }

            log.warn("Could not release the migration lock held by " + holder + ". Please release it with Migrations.releaseLock(), the jooq-migrations:releaseLock Maven goal, or manually with: DELETE FROM " + ctx.render(LOCK), e);
        }
    }

    /**
     * [#20829] Release the lock regardless of its holder, e.g. a stale lock
     * left behind by a crashed migration.
     *
     * @return Whether a lock was released.
     */
    static final boolean forceRelease(DSLContext ctx) {
        if (!exists(ctx))
            return false;

        Record2<String, Timestamp> current = ctx.select(LOCKED_BY, LOCKED_AT).from(LOCK).where(ID.eq(inline(1))).fetchOne();

        if (current == null) {
            if (log.isInfoEnabled())
                log.info("The migration lock is not held by any migration");

            return false;
        }

        int deleted = ctx.transactionResult(c -> c.dsl().deleteFrom(LOCK).where(ID.eq(inline(1))).execute());

        if (deleted > 0 && log.isInfoEnabled())
            log.info("Released the migration lock held by " + current.value1() + " since " + current.value2());

        return deleted > 0;
    }

    private static final void createTableIfNotExists(DSLContext ctx) {
        if (exists(ctx))
            return;

        if (log.isDebugEnabled())
            log.debug("Migration lock table " + ctx.render(LOCK) + " doesn't exist yet. Initialising");

        try {

            // [#20811] Concurrent initialisation is expected to fail, so don't let the
            //          LoggerListener log the exception, which is handled below.
            muted(ctx).transaction(c -> c.dsl()
                .createTableIfNotExists(LOCK)
                .columns(ID, LOCKED_AT, LOCKED_BY)
                .primaryKey(ID)
                .execute()
            );
        }

        // Another migration may have created the table concurrently
        catch (RuntimeException e) {
            if (!exists(ctx))
                throw e;

            if (log.isDebugEnabled())
                log.debug("Migration lock table " + ctx.render(LOCK) + " was initialised concurrently by another migration");
        }
    }

    /**
     * A derived context that doesn't let the {@link org.jooq.tools.LoggerListener}
     * log the exceptions of its statements, for statements whose failure is
     * expected and handled.
     */
    private static final DSLContext muted(DSLContext ctx) {
        Configuration c = ctx.configuration().derive();
        c.data(MUTE, true);
        return c.dsl();
    }

    private static final boolean exists(DSLContext ctx) {
        Table<?> t = ctx.map(LOCK);

        return !ctx
            .meta()
            .filterSchemas(s -> t.getSchema() == null || s.getName().equals(t.getSchema().getName()))
            .filterTables(x -> x.getName().equals(t.getName()))
            .getTables()
            .isEmpty();
    }

    private static final boolean isIntegrityConstraintViolation(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof IntegrityConstraintViolationException)
                return true;
            else if (t instanceof SQLException s && s.getSQLState() != null && s.getSQLState().startsWith("23"))
                return true;
        }

        return false;
    }

    private static final String holder() {
        String host;

        try {
            host = InetAddress.getLocalHost().getHostName();
        }
        catch (UnknownHostException e) {
            host = "unknown";
        }

        String result = System.getProperty("user.name") + "@" + host + " (" + UUID.randomUUID() + ")";
        return result.length() > 255 ? result.substring(result.length() - 255) : result;
    }
}
