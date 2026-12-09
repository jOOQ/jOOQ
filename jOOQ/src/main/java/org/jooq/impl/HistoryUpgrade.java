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

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.jooq.ContentType.INCREMENT;
import static org.jooq.ContentType.SCHEMA;
import static org.jooq.impl.History.HISTORY;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import org.jooq.Commit;
import org.jooq.CommitProvider;
import org.jooq.Commits;
import org.jooq.Configuration;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.File;
import org.jooq.Migrations;
import org.jooq.Table;
import org.jooq.exception.DataMigrationVerificationException;
import org.jooq.tools.JooqLogger;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * [#20810] The upgrade of history tables created by previous jOOQ versions.
 * <p>
 * The history table is itself migrated using jOOQ Migrations: Each version of
 * the history table is a {@link Commit} containing a {@link org.jooq.ContentType#SCHEMA}
 * script of the table, and optionally an {@link org.jooq.ContentType#INCREMENT}
 * script with explicit upgrade statements (e.g. to provide values for existing
 * rows of new <code>NOT NULL</code> columns). See the
 * <code>/org/jooq/migrations/history</code> resources.
 * <p>
 * This meta-migration can't be recorded in the history table that it migrates,
 * so it is run as an unrecorded migration, see
 * {@link MigrationImpl#MigrationImpl(Configuration, Commit, Commit)}.
 *
 * @author Lukas Eder
 */
final class HistoryUpgrade {

    private static final JooqLogger log      = JooqLogger.getLogger(HistoryUpgrade.class);

    /**
     * The resource directory containing the history table versions.
     */
    static final String             RESOURCES = "/org/jooq/migrations/history/";

    /**
     * [#20841] A <code>COMMENT ON</code> statement in a history table version
     * script.
     */
    static final Pattern            P_COMMENT = Pattern.compile("(?im)^\\s*comment\\s+on\\s+[^']*'(?:[^']|'')*'\\s*;");

    /**
     * All versions of the history table, in order, named after the first jOOQ
     * version that created the history table in that shape.
     * <p>
     * Whenever the {@link History} definition changes, a new version must be
     * added both here and to {@link #RESOURCES}.
     */
    static final List<String>       VERSIONS  = Collections.unmodifiableList(Arrays.asList(
        "3.19",
        "3.20",
        "3.22"
    ));

    private HistoryUpgrade() {}

    /**
     * Read a history table version script, or <code>null</code> if it doesn't
     * exist.
     */
    @Nullable
    static final String script(String version, String name) {
        try (InputStream is = HistoryUpgrade.class.getResourceAsStream(RESOURCES + version + "/" + name)) {
            if (is == null)
                return null;

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;

            while ((read = is.read(buffer)) != -1)
                out.write(buffer, 0, read);

            return new String(out.toByteArray(), UTF_8);
        }
        catch (IOException e) {
            throw new DataMigrationVerificationException("Cannot read history table version script: " + version + "/" + name, e);
        }
    }

    /**
     * The commits graph describing all versions of the history table.
     */
    @NotNull
    static final Commits commits(Configuration configuration) {
        Migrations migrations = configuration.dsl().migrations();
        Commits result = migrations.commits();
        Commit commit = result.root();

        for (String version : VERSIONS) {
            List<File> files = new ArrayList<>();
            String schema = script(version, "schema.sql");
            String increment = script(version, "increment.sql");

            if (schema == null)
                throw new DataMigrationVerificationException("Missing history table version script: " + version + "/schema.sql");

            // [#20841] Omit comments in dialects that don't support them
            if (HistoryImpl.NO_SUPPORT_COMMENT.contains(configuration.dialect()))
                schema = P_COMMENT.matcher(schema).replaceAll("");

            // INCREMENT paths must be unique within the graph, SCHEMA paths are the same for all versions
            if (increment != null)
                files.add(migrations.file(version + "-increment.sql", increment, INCREMENT));

            files.add(migrations.file("history.sql", schema, SCHEMA));
            commit = commit.commit(version, "History table of jOOQ " + version, files);
            result.add(commit);
        }

        return result;
    }

    /**
     * The configuration for the unrecorded meta-migration of the history
     * table.
     * <p>
     * The history table is described without schema in the version scripts,
     * and mapped to the history schema by the history context's
     * {@link org.jooq.conf.RenderMapping}, so all settings that relate to the
     * user's migration schemas are removed.
     */
    @NotNull
    static final Configuration configuration(DSLContext historyCtx) {
        return historyCtx.configuration().deriveSettings(s -> {
            s.setMigrationDefaultSchema(null);
            s.setMigrationHistorySchema(null);
            s.setMigrationSchemata(new ArrayList<>());
            s.setInterpreterSearchPath(new ArrayList<>());
            s.setMigrationIgnoreConflicts(false);
            s.setMigrationAllowUndo(false);
            s.setMigrationAutoVerification(true);
            return s;
        });
    }

    /**
     * The column names of the history table in a version.
     */
    static final Set<String> columns(Commit version) {
        for (Table<?> table : version.meta().getTables())
            if (table.getName().equalsIgnoreCase(HISTORY.getName()))
                return columns(table);

        throw new DataMigrationVerificationException("History table version " + version.id() + " doesn't contain the history table");
    }

    static final Set<String> columns(Table<?> table) {
        Set<String> result = new TreeSet<>();

        for (Field<?> field : table.fields())
            result.add(field.getName().toUpperCase());

        return result;
    }

    /**
     * Upgrade an existing history table to the latest version, if needed.
     *
     * @param historyCtx The context in which the history table is accessed.
     * @param table A supplier for the existing history table, as reported by
     *            the database.
     */
    static final void upgrade(DSLContext historyCtx, Supplier<? extends Table<?>> table) {

        // Fast path for history tables that are up to date
        if (columns(table.get()).equals(columns(HISTORY)))
            return;

        // [#20811] Prevent concurrent upgrades, and re-check after acquiring the lock
        MigrationLock.withLock(historyCtx, () -> {
            Set<String> actual = columns(table.get());

            if (!actual.equals(columns(HISTORY)))
                upgrade0(historyCtx, actual);
        });
    }

    private static final void upgrade0(DSLContext historyCtx, Set<String> actual) {
        Configuration configuration = configuration(historyCtx);
        Commits commits = commits(configuration);
        Commit latest = commits.get(VERSIONS.get(VERSIONS.size() - 1));
        Commit current = null;

        // The installed version is identified by the history table's columns, as the history table
        // can't contain its own history
        for (String version : VERSIONS) {
            Commit commit = commits.get(version);
            Set<String> columns = columns(commit);

            if (columns.equals(actual))
                current = commit;
        }

        if (current == null)
            throw new DataMigrationVerificationException(
                """
                Cannot upgrade history table {table}, as its columns don't match any known version of the history table.
                The history table may have been created by a more recent version of jOOQ, or modified manually.

                Actual columns: {actual}
                Known versions: {versions}
                """.replace("{table}", "" + historyCtx.map(HISTORY))
                   .replace("{actual}", "" + actual)
                   .replace("{versions}", "" + VERSIONS)
            );

        log.info("Upgrading history table " + historyCtx.map(HISTORY) + " from version " + current.id() + " to version " + latest.id());
        new MigrationImpl(configuration.derive((CommitProvider) () -> commits), current, latest).execute();
    }
}
