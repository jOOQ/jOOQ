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

import static java.lang.Boolean.FALSE;
import static java.lang.Boolean.TRUE;
import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.emptyMap;
import static java.util.Collections.emptySet;
import static java.util.Collections.unmodifiableList;
import static java.util.stream.Collectors.joining;
import static org.jooq.ContentType.SCRIPT;
// ...
import static org.jooq.SQLDialect.YUGABYTEDB;
import static org.jooq.impl.DSL.coalesce;
import static org.jooq.impl.DSL.createSchemaIfNotExists;
import static org.jooq.impl.DSL.dropSchemaIfExists;
import static org.jooq.impl.DSL.inline;
import static org.jooq.impl.DSL.max;
import static org.jooq.impl.DSL.name;
import static org.jooq.impl.DSL.select;
import static org.jooq.impl.DSL.table;
import static org.jooq.impl.History.HISTORY;
import static org.jooq.impl.HistoryImpl.initCtx;
import static org.jooq.impl.HistoryResolution.OPEN;
import static org.jooq.impl.HistoryStatus.FAILURE;
import static org.jooq.impl.HistoryStatus.MIGRATING;
import static org.jooq.impl.HistoryStatus.REVERTING;
import static org.jooq.impl.HistoryStatus.STARTING;
import static org.jooq.impl.HistoryStatus.SUCCESS;
import static org.jooq.impl.Internal.toJSONString;
import static org.jooq.impl.SchemaImpl.DEFAULT_SCHEMA;
import static org.jooq.impl.Tools.collect;
import static org.jooq.impl.Tools.map;
import static org.jooq.tools.StringUtils.isEmpty;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.function.Supplier;

import org.jooq.Commit;
import org.jooq.Commits;
import org.jooq.Configuration;
import org.jooq.Constants;
import org.jooq.ContextTransactionalRunnable;
import org.jooq.DSLContext;
import org.jooq.File;
import org.jooq.Files;
import org.jooq.HistoryVersion;
import org.jooq.Meta;
import org.jooq.Migration;
import org.jooq.Name;
import org.jooq.MigrationConflict;
import org.jooq.MigrationContext;
import org.jooq.MigrationListener;
import org.jooq.Queries;
import org.jooq.Query;
import org.jooq.SQLDialect;
import org.jooq.Schema;
import org.jooq.Table;
import org.jooq.Tag;
import org.jooq.Version;
import org.jooq.conf.MigrationSchema;
import org.jooq.conf.SettingsTools;
import org.jooq.conf.Warning;
import org.jooq.exception.DataAccessException;
import org.jooq.exception.DataMigrationException;
import org.jooq.exception.DataMigrationVerificationException;
import org.jooq.impl.DefaultParseContext.IgnoreQuery;
import org.jooq.impl.MigrationConflicts.GeneratedQuery;
import org.jooq.tools.JooqLogger;
import org.jooq.tools.StopWatch;
import org.jooq.tools.StringUtils;
import org.jooq.tools.json.JSONArray;


/**
 * @author Lukas Eder
 */
final class MigrationImpl extends AbstractScope implements Migration {

    static final JooqLogger log = JooqLogger.getLogger(MigrationImpl.class);

    /**
     * [#9684] Dialects that don't allow for running DDL statements in a
     * transaction, along with other statements.
     * <p>
     * By default (<code>ysql_yb_ddl_transaction_block_enabled=false</code>, up
     * to YugabyteDB 2026.1), YugabyteDB runs DDL statements in separate
     * transactions. A schema change like <code>ALTER TABLE</code> aborts all
     * other transactions that are active on the same tablet, including the
     * migration's own one, if it has written to the altered table. In colocated
     * databases, all tables share a tablet, so writing to the history table is
     * sufficient.
     */
    static final Set<SQLDialect> NO_SUPPORT_DDL_IN_TRANSACTION  = SQLDialect.supportedBy(YUGABYTEDB);

    /**
     * [#9684] Dialects whose identity values aren't sequential, meaning they
     * don't reflect the order of the history, and may not fit in an
     * {@link Integer}.
     */
    static final Set<SQLDialect> NO_SUPPORT_SEQUENTIAL_IDENTITY = SQLDialect.supportedBy();

    /**
     * The migration history, or <code>null</code> if this is an unrecorded
     * migration (see {@link #MigrationImpl(Configuration, Commit, Commit)}).
     */
    final HistoryImpl         history;
    final Map<String, String> properties;
    final Commit              to;
    Commit                  from;
    Queries                 queries;
    Commits                 commits;
    List<MigrationConflict> conflicts;

    MigrationImpl(Configuration configuration, Commit to) {
        super(initCtx(
            configuration.derive(new ThreadLocalTransactionProvider(configuration.systemConnectionProvider())),
            configuration.settings().getMigrationDefaultSchema()
        ));

        this.properties = new LinkedHashMap<>();
        this.to = to;
        this.history = new HistoryImpl(configuration());
    }

    /**
     * [#20810] Create an unrecorded migration between two explicit commits.
     * <p>
     * An unrecorded migration doesn't read or write any migration history.
     * As such, it doesn't verify the history's state or checksums, and it
     * doesn't verify or revert untracked objects. It is used e.g. to migrate
     * the migration history table itself, which can't be recorded in itself.
     * Conflicts and the validity of commits are still verified.
     */
    MigrationImpl(Configuration configuration, Commit from, Commit to) {
        super(initCtx(
            configuration.derive(new ThreadLocalTransactionProvider(configuration.systemConnectionProvider())),
            configuration.settings().getMigrationDefaultSchema()
        ));

        this.properties = new LinkedHashMap<>();
        this.to = to;
        this.from = from;
        this.history = null;
    }

    static final Schema schema(MigrationSchema schema) {
        return new SchemaImpl(name(schema.getCatalog(), schema.getSchema()));
    }

    @Override
    public final Commit from() {

        // [#20811] Migrations are locked in execute() and baseline(), see lock()
        if (from == null)
            from = currentCommit();

        return from;
    }

    @Override
    public final Commit fromSnapshot() {
        if (configuration().commercial()) {






        }

        return null;
    }

    @Override
    public final Commit to() {
        return to;
    }

    @Override
    public final Migration property(String name, String value) {
        properties.put(MigrationProperties.validName(name), value);

        // [#20831] Anything computed from commit content may depend on the property
        queries = null;
        conflicts = null;

        if (history != null)
            history.invalidate();

        return this;
    }

    /**
     * [#20831] Compute commit content with this migration's properties, which
     * take precedence over the properties of the commits' configuration, and
     * over {@link org.jooq.conf.Settings#getMigrationProperties()}.
     */
    private final <T> T withProperties(Supplier<T> action) {
        return MigrationProperties.scoped(configuration().settings(), properties, action);
    }

    private final void withProperties(Runnable action) {
        MigrationProperties.scoped(configuration().settings(), properties, action);
    }

    @Override
    public final Queries queries() {
        return withProperties(() -> {
            if (queries == null)
                queries = queries0(false);

            return queries;
        });
    }

    final Queries queries0(boolean baseline) {
        if (baseline)
            return dsl().queries();

        Files files = from().migrateTo(to());
        return files.from().migrateTo(files.to());
    }

    /**
     * [#20830] The listener notifying the {@link MigrationListener}
     * instances of the {@link Configuration} and the listener scripts of the
     * {@link Commits}, if any.
     */
    private final MigrationListener listener() {
        return new MigrationListeners(
            configuration,
            commits() instanceof CommitsImpl c && !c.listenerScripts.isEmpty()
                ? new ScriptMigrationListener(c.listenerScripts)
                : null
        );
    }

    private final Commits commits() {
        if (commits == null)
            commits = configuration().commitProvider().provide();

        return commits;
    }

    @Override
    public final List<MigrationConflict> conflicts() {
        return withProperties(() -> {
            if (conflicts == null)
                conflicts = conflicts0();

            return conflicts;
        });
    }

    private final List<MigrationConflict> conflicts0() {

        // [#20807] Undo migrations are explicitly opted into via Settings.migrationAllowUndo
        if (undo())
            return emptyList();

        Files files = from().migrateTo(to());
        List<GeneratedQuery> generated = new ArrayList<>();
        ((VersionImpl) files.from()).migrateTo(files.to(), generated);

        List<MigrationConflict> result = new ArrayList<>();
        result.addAll(MigrationConflicts.conflicts(dsl(), generated));
        result.addAll(MigrationConflicts.conflicts(files));
        return unmodifiableList(result);
    }

    /**
     * Whether this migration undoes commits, i.e. whether {@link #to()} is an
     * ancestor of {@link #from()}.
     */
    private final boolean undo() {
        return !from().equals(to()) && ((AbstractNode<Commit>) from()).commonAncestor(to()).equals(to());
    }

    /**
     * [#20810] The mismatches between the checksums recorded in the history and
     * the actual checksums of the commits that are applied at a commit.
     */
    private final List<String> checksumMismatches(Commit current) {
        return MigrationChecksums.mismatches(history.recordedChecksums(), commits(), current);
    }

    /**
     * [#20845] Verify that no commits have been added to the graph before
     * commits that had already been applied, which would make them look as if
     * they had been applied, too.
     */
    private final void verifyNoInsertedCommits(Commit current) {
        Map<Commit, Set<Commit>> inserted = MigrationChecksums.inserted(history.checksumRecords(), commits(), current);

        if (!inserted.isEmpty()) {
            StringBuilder sb = new StringBuilder();

            for (Entry<Commit, Set<Commit>> e : inserted.entrySet())
                sb.append("- Commit ").append(e.getKey().id())
                  .append(" was added before the already applied commit(s) ")
                  .append(e.getValue().stream().map(Commit::id).collect(joining(", ")))
                  .append('\n');

            throw new DataMigrationVerificationException(
                """
                Commits have been added before commits that have already been applied:
                {inserted}
                The added commits have never been applied, but they are now ancestors of the installed version {current}.
                With file based migrations, this happens when a commit without explicit parents (e.g. in an XML sidecar)
                has an ID that sorts between the IDs of already applied commits, as its parent is the commit whose ID sorts
                just before it.

                Possible remedies:
                - Give the added commits IDs that sort after the installed version {current}.
                - Declare the parents of commits explicitly.
                """.replace("{inserted}", sb.toString())
                   .replace("{current}", current.id())
            );
        }
    }

    private final void verifyChecksums(Commit current) {
        List<String> mismatches = checksumMismatches(current);

        if (!mismatches.isEmpty()) {
            StringBuilder sb = new StringBuilder();

            for (String mismatch : mismatches)
                sb.append("- ").append(mismatch).append('\n');

            throw new DataMigrationVerificationException(
                """
                Checksum mismatch: The migration specification of commits that have already been applied has been modified:
                {mismatches}
                Possible remedies:
                - Revert the changes, and move them to a new commit.
                - If the changes are intentional (e.g. increments have been generated for already applied commits using
                  Commits.generateIncrements()), set a new baseline at the currently installed version {current}, which
                  records the current checksums.
                """.replace("{mismatches}", sb.toString())
                   .replace("{current}", current.id())
            );
        }
    }

    private final void verifyConflicts(DefaultMigrationContext ctx) {
        if (ctx.baseline() || TRUE.equals(ctx.settings().isMigrationIgnoreConflicts()))
            return;

        List<MigrationConflict> c = conflicts();

        if (!c.isEmpty()) {
            StringBuilder sb = new StringBuilder();

            for (MigrationConflict conflict : c)
                sb.append("- ").append(conflict.message()).append('\n');

            throw new DataMigrationVerificationException(
                """
                Migration from {from} to {to} has {count} conflict(s):
                {conflicts}
                Conflicts are produced by potentially destructive statements that are generated from SCHEMA files,
                or by INCREMENT or SCRIPT files containing a {marker} comment.

                Possible remedies:
                - Complement the SCHEMA files by explicit INCREMENT files, e.g. using Commits.generateIncrements() or
                  the generateIncrements Maven goal. Review the generated INCREMENT files, replace potentially destructive
                  statements by better ones (e.g. a RENAME instead of a DROP and ADD), and remove their {marker}
                  comments.
                - Add a {ignore} comment to the SCHEMA file that produces the conflict.
                - Use Settings.migrationIgnoreConflicts to ignore all conflicts of this migration (at your own risk!)
                """.replace("{from}", from().id())
                   .replace("{to}", to().id())
                   .replace("{count}", "" + c.size())
                   .replace("{conflicts}", sb.toString())
                   .replace("{marker}", MigrationConflict.MARKER)
                   .replace("{ignore}", MigrationConflict.IGNORE_MARKER)
            );
        }
    }

    @Override
    public final Queries untracked() {
        if (history == null)
            return dsl().queries();

        return withProperties(() -> untracked(false, history.schemas()).apply());
    }

    @Override
    public final Queries revertUntracked() {
        if (history == null)
            return dsl().queries();

        return withProperties(() -> untracked(false, history.schemas()).revert());
    }

    @Override
    public final void verify() {
        withProperties(() -> {
            HistoryRecord currentRecord = history == null ? null : verifyResolved();
            verify0(migrationContext(false), currentRecord);
        });
    }

    @Override
    public void baseline() {
        withProperties(() -> lock(() -> execute0(true)));
    }

    /**
     * [#20827] Verify that there's no failed or interrupted migration that
     * hasn't been resolved yet. This is a verification of the database state,
     * not of the migration, so it is performed even without
     * {@link org.jooq.conf.Settings#isMigrationAutoVerification()}.
     * <p>
     * [#9684] This should be called prior to {@link #migrationContext(boolean)},
     * which is expensive, as it compares the actual and expected schemas.
     *
     * @return The current history record, if any.
     */
    private final HistoryRecord verifyResolved() {
        HistoryRecord currentRecord = history.currentHistoryRecord(false);

        if (currentRecord != null) {
            switch (currentRecord.getStatus()) {
                case FAILURE:
                    throw new DataMigrationVerificationException("Previous migration attempt from " + currentRecord.getMigratedFrom() + " to " + currentRecord.getMigratedTo() + " has failed. Please resolve before migrating." + howToResolve(currentRecord));

                // [#20823] Concurrent migrations are prevented by the migration lock, so
                //          these states can only be left behind by an interrupted migration
                case STARTING:
                case REVERTING:
                case MIGRATING:
                    throw new DataMigrationVerificationException("Previous migration attempt from " + currentRecord.getMigratedFrom() + " to " + currentRecord.getMigratedTo() + " was interrupted in status " + currentRecord.getStatus() + ". Please resolve before migrating." + howToResolve(currentRecord));
            }
        }

        return currentRecord;
    }

    /**
     * [#9684] How to resolve a failed or interrupted migration.
     */
    private static final String howToResolve(HistoryRecord record) {
        return """

            Statements of that attempt may have been applied partially, e.g. in dialects without transactional DDL. To resolve it:
            - Check the database schema against version {from}, and fix it manually if needed.
            - Mark the attempt as resolved with History.resolve(String), e.g. ctx.migrations().history().resolve("Fixed manually"),
              or with the jooq-migrations:resolve Maven goal.
            The next migration then starts from version {from} again.
            """.replace("{from}", record.getMigratedFrom()).stripTrailing();
    }

    private final void verify0(DefaultMigrationContext ctx, HistoryRecord currentRecord) {

        // [#20810] Unrecorded migrations don't have any history to verify
        if (history == null) {
            if (commits().get(from().id()) == null)
                throw new DataMigrationVerificationException("Commit is not available from CommitProvider: " + from().id());
            if (commits().get(to().id()) == null)
                throw new DataMigrationVerificationException("Commit is not available from CommitProvider: " + to().id());

            verifyConflicts(ctx);
            verifyDecrements(ctx);
            verifyValid(ctx);
            return;
        }

        if (currentRecord != null) {
            Commit currentCommit = commits().get(currentRecord.getMigratedTo());

            if (currentCommit == null)
                throw new DataMigrationVerificationException("Version currently installed is not available from CommitProvider: " + currentRecord.getMigratedTo());

            // [#20810] A baseline accepts the current checksums
            if (!ctx.baseline()) {
                verifyNoInsertedCommits(currentCommit);
                verifyChecksums(currentCommit);
            }
        }

        validateCommitProvider(ctx, from());
        validateCommitProvider(ctx, to());
        revertUntracked(ctx, null, currentRecord);
        verifyConflicts(ctx);
        verifyDecrements(ctx);
        verifyValid(ctx);
    }

    /**
     * [#20821] Verify that the {@link org.jooq.ContentType#DECREMENT} files of
     * all commits that a forward migration applies revert their commits, such
     * that wrong decrements are detected when migrating towards a commit, not
     * only when undoing it.
     */
    private final void verifyDecrements(DefaultMigrationContext ctx) {












    }




























    private final void verifyValid(DefaultMigrationContext ctx) {
        if (!to().valid() && !TRUE.equals(ctx.settings().isMigrationAllowInvalidCommits()))
            throw new DataMigrationVerificationException(
                """
                Commit is not a valid commit to migrate to: {commit}
                Invalid commits include:
                - Uncommitted or untracked changes in the GitCommitProvider
                - Commits leading to inconsistent migration states due to editing of commit paths
                """.replace("{commit}", to().id())
            );
    }

    private final void validateCommitProvider(DefaultMigrationContext ctx, Commit commit) {
        if (commits().get(commit.id()) == null)
            throw new DataMigrationVerificationException("Commit is not available from CommitProvider: " + commit.id());

        for (Schema schema : history.lookup(commit.meta().getSchemas()))
            if (!isEmpty(schema.getName()) && !ctx.migratedSchemas().contains(schema))
                throw new DataMigrationVerificationException(
                    """
                    Schema is referenced from commit, but not configured for migration: {schema}.
                    The commit referencing the schema: {commit}.

                    All schemas that are referenced from commits in a migration must be configured for
                    inclusion in the migration.
                    """.replace("{schema}", schema.toString())
                       .replace("{commit}", commit.toString())
                );
    }

    static final record Untracked(Configuration configuration, Meta target, Meta existing) {
        Queries revert() {
            if (existing() == null)
                return configuration().dsl().queries();
            else
                return diff(existing(), target());
        }

        Queries apply() {
            if (target() == null)
                return configuration().dsl().queries();
            else
                return diff(target(), existing());
        }

        /**
         * [#20813] Compare the actual schema with the expected schema.
         * <p>
         * Users may use unnamed constraints in migration scripts, to which the
         * database assigns synthetic names. Such name differences must be
         * ignored when comparing the actual schema with the expected schema,
         * regardless of whether migrations are run via the API or e.g. via the
         * Maven plugin.
         */
        private Queries diff(Meta from, Meta to) {
            return new Diff(
                configuration().deriveSettings(s -> s.withMigrationIgnoreUnnamedConstraintDiffs(true)),
                new org.jooq.MigrationConfiguration(),
                from,
                to,

                // [#21102] The existing schema is read from the database
                existing()
            ).queries();
        }
    }

    private final Untracked untracked(boolean baseline, Set<Schema> includedSchemas) {
        if (scriptsOnly())
            return new Untracked(configuration(), null, null);

        MigrationSchema hs = settings().getMigrationHistorySchema();
        MigrationSchema ds = settings().getMigrationDefaultSchema();

        Set<Table<?>> historyTables = new HashSet<>();

        // [#20811] The migration lock table resides in the same schema as the history table
        for (Name n : asList(HISTORY.getUnqualifiedName(), MigrationLock.LOCK.getUnqualifiedName()))
            if (hs != null || ds != null)
                historyTables.add(table(schema(hs != null ? hs : ds).getQualifiedName().append(n)));
            else
                historyTables.addAll(map(includedSchemas, s -> table(s.getQualifiedName().append(n))));

        Meta target = (baseline ? to() : from()).meta();
        Meta existing = dsl().meta()
            .filterSchemas(includedSchemas::contains)
            .filterTables(t -> !historyTables.contains(t));

        Set<Schema> expectedSchemas = new HashSet<>();
        expectedSchemas.addAll(history.lookup(from().meta().getSchemas()));
        expectedSchemas.addAll(history.lookup(to().meta().getSchemas()));
        expectedSchemas.retainAll(includedSchemas);

        if (ds != null) {
            Schema d = DEFAULT_SCHEMA.get();

            if (expectedSchemas.contains(d) && includedSchemas.contains(d))
                expectedSchemas.add(schema(ds));
        }

        schemaLoop:
        for (Schema schema : existing.getSchemas()) {
            if (!includedSchemas.contains(schema))
                continue schemaLoop;

            if (!expectedSchemas.contains(schema))
                existing = existing.apply(dropSchemaIfExists(schema).cascade());
            else
                target = target.apply(createSchemaIfNotExists(schema));
        }

        return new Untracked(configuration(), target, existing);
    }

    private final boolean scriptsOnly() {
        boolean result = false;

        for (Commit commit : commits()) {
            for (File file : commit.delta())
                if (file.type() != SCRIPT)
                    return false;
                else
                    result = true;
        }

        return result;
    }

    private final void revertUntracked(
        DefaultMigrationContext ctx,
        MigrationListener listener,
        HistoryRecord currentRecord
    ) {
        if (ctx.revertUntrackedQueries.queries().length > 0) {
            if (!TRUE.equals(dsl().settings().isMigrationRevertUntracked())) {
                if (currentRecord == null) {
                    throw new DataMigrationVerificationException(
                        """
                        Non-empty difference between actual schema and migration root:
                        {queries}

                        Possible remedies:
                        - Use the baseline command to automatically set a baseline.
                        """.replace("{queries}", untrackedDisplay(ctx.untrackedQueries))
                    );
                }
                else {

                    // [#20829] Narrow down the possible reasons using the recorded checksums
                    Commit installed = ctx.baseline() ? ctx.migrationTo : ctx.migrationFrom;
                    Map<String, Map<String, String>> recorded = history.recordedChecksums();
                    List<String> mismatches = MigrationChecksums.mismatches(recorded, commits(), installed);
                    boolean unmodified = mismatches.isEmpty() && MigrationChecksums.recordedAll(recorded, installed);

                    throw new DataMigrationVerificationException(
                        (ctx.baseline()
                            ? "Non-empty difference between actual schema and baseline schema version " + installed.id()
                            : "Non-empty difference between actual schema and migration from version " + installed.id())
                        + ":\n" + untrackedDisplay(ctx.untrackedQueries) + "\n\n"
                        + untrackedReasons(ctx.baseline(), installed, mismatches, unmodified)
                    );
                }
            }
            else if (listener != null)
                execute(ctx, listener, ctx.revertUntrackedQueries, true);
        }
    }

    /**
     * [#20829] The maximum number of untracked queries that are displayed in
     * an error message.
     */
    static final int UNTRACKED_DISPLAY_LIMIT = 20;

    /**
     * [#20829] The untracked queries, limited to
     * {@link #UNTRACKED_DISPLAY_LIMIT} queries, as the full difference can be
     * long.
     */
    private final String untrackedDisplay(Queries untracked) {
        Query[] q = untracked.queries();

        if (q.length <= UNTRACKED_DISPLAY_LIMIT)
            return "" + untracked;
        else
            return dsl().queries(Arrays.copyOf(q, UNTRACKED_DISPLAY_LIMIT))
                + "\n-- ... and " + (q.length - UNTRACKED_DISPLAY_LIMIT) + " more statement(s). See all of them using"
                + "\n-- Migration.logUntracked() or the jooq-migrations:logUntracked Maven goal.";
    }

    /**
     * [#20829] The possible reasons for a non-empty difference between the
     * actual and the expected schema, narrowed down using the checksums
     * recorded in the migration history.
     *
     * @param installed The version whose schema is expected.
     * @param mismatches The checksum mismatches of <code>installed</code>.
     * @param unmodified Whether the checksums prove that the migration
     *            specification up to <code>installed</code> hasn't been
     *            modified.
     */
    private static final String untrackedReasons(boolean baseline, Commit installed, List<String> mismatches, boolean unmodified) {
        StringBuilder sb = new StringBuilder();
        List<String> reasons = new ArrayList<>();
        List<String> remedies = new ArrayList<>();

        if (!mismatches.isEmpty()) {
            sb.append("The checksums recorded in the migration history show that the migration specification of versions\n")
              .append("that have already been installed has been modified:\n");

            for (String mismatch : mismatches)
                sb.append("- ").append(mismatch).append('\n');

            sb.append("""

                Possible remedies:
                - Revert changes to the migration specification and move those changes to a new version.

                If this doesn't explain the difference, other possible reasons are:
                """);
        }
        else if (unmodified) {
            sb.append("The checksums recorded in the migration history show that the migration specification of the\n")
              .append("installed versions hasn't been modified.\n\n");
        }
        else {
            reasons.add("The migration specification of a version that has already been installed has been modified.");
            remedies.add("- Revert changes to the migration specification and move those changes to a new version.\n");
        }

        if (baseline) {
            reasons.add("The baseline version " + installed.id() + " does not correspond to the actual database version.");
            remedies.add("- Specify the correct baseline version that corresponds to the actual database version.\n");
        }

        reasons.add("The database schemas contain untracked objects.");
        remedies.add("""
            - Use Settings.migrationRevertUntracked to automatically drop unknown objects (at your own risk!)
            - Manually drop or move unknown objects outside of managed schemas.
            - Update migration scripts to track missing objects (including adding them automatically).
            """);

        reasons.add("There's a false positive reported by the database / org.jooq.Meta. Please consider reporting\n   it here: https://jooq.org/bug");
        remedies.add(null);

        if (mismatches.isEmpty())
            sb.append(baseline ? "Setting a baseline can fail for at least " : "This can happen for at least ")
              .append(reasons.size()).append(" reasons:\n");

        for (int i = 0; i < reasons.size(); i++)
            sb.append(i + 1).append(") ").append(reasons.get(i)).append('\n');

        for (int i = 0; i < remedies.size(); i++)
            if (remedies.get(i) != null)
                sb.append("\nPossible remedies if ").append(i + 1).append("):\n").append(remedies.get(i));

        return sb.toString();
    }

    final DefaultMigrationContext migrationContext(boolean baseline) {
        Set<Schema> schemas = history == null ? emptySet() : history.schemas();

        return new DefaultMigrationContext(
            configuration(),
            schemas,
            from(),
            to(),
            queries0(baseline),
            history == null ? new Untracked(configuration(), null, null) : untracked(baseline, schemas),
            baseline
        );
    }

    @Override
    public final void execute() {
        withProperties(() -> lock(() -> execute0(false)));
    }

    /**
     * [#20811] Run an action while holding the migration lock, which prevents
     * concurrent migrations.
     * <p>
     * Unrecorded migrations aren't locked here, as they don't have a history.
     * Their callers are responsible for locking, if needed.
     */
    private final void lock(Runnable action) {
        if (history == null) {
            action.run();
            return;
        }

        history.initSchema();
        MigrationLock.withLock(history.historyCtx, () -> {

            // Another migration may have changed the history while we were waiting for the lock
            from = null;
            queries = null;
            conflicts = null;
            history.refresh();

            action.run();
        });
    }

    void execute0(boolean baseline) {
        if (history == null) {
            executeUnrecorded(baseline);
            return;
        }

        // TODO: Transactions don't really make sense in most dialects. In some, they do
        //       e.g. PostgreSQL supports transactional DDL. Check if we're getting this right.
        run(() -> {

            // [#20827] Failed or interrupted migrations are always verified, even without auto verification
            HistoryRecord currentRecord = verifyResolved();
            DefaultMigrationContext ctx = migrationContext(baseline);
            MigrationListener listener = listener();

            if (!FALSE.equals(dsl().settings().isMigrationAutoVerification()))
                verify0(ctx, currentRecord);

            // [#20807] Conflicts, too
            else
                verifyConflicts(ctx);

            init();
            Throwable failure = null;

            try {
                listener.migrationStart(ctx);
                int untracked = ctx.revertUntrackedQueries.queries().length;

                if (baseline) {
                    if (history.available()
                        && history.current().version().id().equals(to().id())
                        && untracked == 0

                        // [#20810] Record the current checksums, if they haven't been recorded yet, or if they changed
                        && (!to().valid() || history.recordedChecksums().containsKey(to().id()))
                        && checksumMismatches(to()).isEmpty()
                    ) {
                        if (log.isInfoEnabled())
                            log.info("Current version is already set to baseline version: " + to().id());

                        return;
                    }

                    if (log.isInfoEnabled())
                        log.info("Setting baseline to " + to().id());

                    if (untracked == 0) {
                        createRecord(ctx, SUCCESS, from(), to(), "New baseline");
                    }
                    else {
                        if (log.isInfoEnabled())
                            log.info("Reverting untracked changes (number of queries: " + untracked + ")");

                        StopWatch watch = new StopWatch();
                        HistoryRecord record = createRecord(ctx, STARTING, from(), to(), "New baseline");

                        try {
                            log(watch, record, REVERTING);
                            revertUntracked(ctx, listener, record);
                            log(watch, record, SUCCESS);
                        }

                        // [#20824] Errors are migration failures, too
                        catch (Throwable e) {
                            if (log.isErrorEnabled())
                                log.error("Setting " + to().id() + " as baseline failed: " + e.getMessage());

                            throw logFailure(watch, record, e);
                        }
                    }

                    return;
                }

                if (from().equals(to())) {
                    if (log.isInfoEnabled())
                        log.info("Version " + to().id() + " is already installed as the current version.");

                    if (untracked == 0)
                        return;
                    else if (log.isInfoEnabled())
                        log.info("Reverting untracked changes (number of queries: " + untracked + ")");
                }

                // TODO: Implement preconditions
                // TODO: Implement a listener with a variety of pro / oss features
                // TODO: Implement additional out-of-the-box sanity checks
                // TODO: Add some migration settings, e.g. whether HISTORY.SQL should be filled
                // TODO: Migrate the HISTORY table with the Migration API

                else if (log.isInfoEnabled()) {
                    Commit snapshot = fromSnapshot();
                    log.info("Version " + from().id() + " is being migrated to " + to().id() + (snapshot != null ? " (from snapshot: " + snapshot.id() + ")" : ""));
                }

                StopWatch watch = new StopWatch();

                // TODO: Make logging configurable
                if (log.isDebugEnabled())
                    for (Query query : queries())
                        log.debug(dsl().renderInlined(query));

                HistoryRecord record = createRecord(ctx, STARTING);

                try {
                    log(watch, record, REVERTING);
                    revertUntracked(ctx, listener, record);
                    log(watch, record, MIGRATING);
                    execute(ctx, listener, queries(), false);
                    log(watch, record, SUCCESS);
                }

                // [#20824] Errors are migration failures, too
                catch (Throwable e) {
                    if (log.isErrorEnabled())
                        log.error("Version " + from().id() + " migration to " + to().id() + " failed: " + e.getMessage());

                    throw logFailure(watch, record, e);
                }
            }
            catch (Throwable e) {
                failure = e;
                migrationFailure(listener, ctx, e);
                throw e;
            }
            finally {
                migrationEnd(listener, ctx, failure);
            }
        });
    }

    /**
     * [#20810] Execute an unrecorded migration.
     */
    private final void executeUnrecorded(boolean baseline) {
        if (baseline)
            throw new DataMigrationVerificationException("Cannot set a baseline for an unrecorded migration");

        run(() -> {
            DefaultMigrationContext ctx = migrationContext(false);
            MigrationListener listener = listener();

            if (!FALSE.equals(dsl().settings().isMigrationAutoVerification()))
                verify0(ctx, null);
            else
                verifyConflicts(ctx);

            Throwable failure = null;

            try {
                listener.migrationStart(ctx);

                if (log.isInfoEnabled())
                    log.info("Version " + from().id() + " is being migrated to " + to().id() + " (unrecorded)");

                execute(ctx, listener, queries(), false);
            }
            catch (Throwable e) {
                failure = e;
                migrationFailure(listener, ctx, e);
                throw e;
            }
            finally {
                migrationEnd(listener, ctx, failure);
            }
        });
    }

    /**
     * [#20847] Call
     * {@link MigrationListener#migrationFailure(MigrationContext)} without
     * masking the migration failure.
     */
    private static final void migrationFailure(MigrationListener listener, DefaultMigrationContext ctx, Throwable failure) {

        // The redo log exception is an internal wrapper of the actual failure
        ctx.exception(failure instanceof DataMigrationRedoLogException && failure.getCause() != null ? failure.getCause() : failure);

        try {
            listener.migrationFailure(ctx);
        }
        catch (Throwable e) {
            failure.addSuppressed(e);
        }
    }

    /**
     * [#20826] Call {@link MigrationListener#migrationEnd(MigrationContext)}
     * without masking a migration failure, if any.
     */
    private static final void migrationEnd(MigrationListener listener, MigrationContext ctx, Throwable failure) throws Throwable {
        try {
            listener.migrationEnd(ctx);
        }
        catch (Throwable e) {
            if (failure == null)
                throw e;

            failure.addSuppressed(e);
        }
    }

    /**
     * An internal wrapper class for exceptions that allows for re-creating the
     * {@link HistoryRecord} in case it was rolled back.
     */
    static final class DataMigrationRedoLogException extends DataMigrationException {

        final HistoryRecord record;

        public DataMigrationRedoLogException(HistoryRecord record, Throwable cause) {
            super("Redo log", cause);

            this.record = record;
        }
    }

    private final HistoryRecord createRecord(
        DefaultMigrationContext ctx,
        HistoryStatus status
    ) {
        return createRecord(ctx, status, from(), to());
    }

    private final HistoryRecord createRecord(
        DefaultMigrationContext ctx,
        HistoryStatus status,
        Commit from0,
        Commit to0
    ) {
        return createRecord(ctx, status, from0, to0, null);
    }

    private final HistoryRecord createRecord(
        DefaultMigrationContext ctx,
        HistoryStatus status,
        Commit from0,
        Commit to0,
        String message
    ) {
        HistoryRecord record = history.historyCtx.newRecord(HISTORY);

        // [#9684] This can't conflict with concurrent migrations because of the MigrationLock
        if (NO_SUPPORT_SEQUENTIAL_IDENTITY.contains(dsl().dialect()))
            record.setId(1 + history.historyCtx.fetchValue(select(coalesce(max(HISTORY.ID), inline(0))).from(HISTORY)));

        String hostName;

        try {
            hostName = InetAddress.getLocalHost().getHostName();
        }
        catch (UnknownHostException e) {
            hostName = "unknown";
        }

        String sql;

        if (ctx.untrackedQueries.queries().length > 0) {
            sql = "-- Reverting untracked objects:\n"
                + ctx.revertUntrackedQueries;

            if (ctx.migrationQueries.queries().length > 0)
                sql += "\n-- Migration queries:\n"
                    + ctx.migrationQueries;
        }
        else
            sql = ctx.migrationQueries.toString();

        record
            .setJooqVersion(Constants.VERSION)
            .setMigratedAt(new Timestamp(dsl().configuration().clock().instant().toEpochMilli()))
            .setMigratedFrom(from0.id())
            .setMigratedTo(to0.id())
            .setMigratedToMessage(to0.message())
            .setMigratedToTags(toJSONString(map(to0.tags(), Tag::id)))
            .setMigrationTime(0L)
            .setClientUserName(System.getProperty("user.name"))
            .setClientHostName(hostName)
            .setSql(sql)
            .setSqlCount(ctx.untrackedQueries.queries().length  + ctx.migrationQueries.queries().length)
            .setStatus(status)
            .setStatusMessage(message)

            // [#20810] The first migration and baselines record the checksums of all the applied commits
            .setChecksums(MigrationChecksums.json(from0, to0, ctx.baseline() || !history.available()))
            .insert();

        return record;
    }

    private final void log(StopWatch watch, HistoryRecord record, HistoryStatus status) {
        log(watch, record, status, null, null);
    }

    private final void log(StopWatch watch, HistoryRecord record, HistoryStatus status, HistoryResolution resolution, String message) {
        record.setMigrationTime(watch.split() / 1000000L)
              .setStatus(status);

        if (message != null)
            record.setStatusMessage(message);

        if (resolution != null)
            record.setResolution(resolution);

        record.update();
    }

    /**
     * Record a migration failure in the history, and return the exception that
     * makes {@link #run(ContextTransactionalRunnable)} apply the redo log.
     * <p>
     * In dialects that abort the transaction after an error (e.g. PostgreSQL),
     * the <code>FAILURE</code> history record can't be written in the failed
     * transaction anymore. An exception from that attempt must not prevent the
     * redo log from writing it after the rollback, nor mask the actual
     * failure.
     */
    private final DataMigrationRedoLogException logFailure(StopWatch watch, HistoryRecord record, Throwable failure) {
        StringWriter s = new StringWriter();
        failure.printStackTrace(new PrintWriter(s));

        try {
            log(watch, record, FAILURE, OPEN, s.toString());
        }
        catch (RuntimeException e) {
            if (log.isDebugEnabled())
                log.debug("Could not record migration failure in the migration's transaction. It will be recorded by the redo log.", e);
        }

        return new DataMigrationRedoLogException(record, failure);
    }

    private final void execute(DefaultMigrationContext ctx, MigrationListener listener, Queries q, boolean untracked) {
        // TODO: Can we access the individual Queries from Version, if applicable?
        // TODO: Set the ctx.queriesFrom(), ctx.queriesTo(), and ctx.queries() values
        listener.queriesStart(ctx);

        // [#20844] Unsupported, non-essential features may be ignored
        Warning onUnsupportedComments = MigrationCompatibility.onUnsupportedComments(configuration(), Warning.THROW);

        // TODO: Make batching an option: queries().executeBatch();
        Query[] queries = q.queries();
        for (int i = 0; i < queries.length; i++) {
            Query query = queries[i];
            ctx.query(query);
            listener.queryStart(ctx);

            try {
                MigrationCompatibility.execute(configuration(), onUnsupportedComments, query);
            }

            // [#20829] Attribute the failing statement to its position, and if possible, its commit and file
            catch (RuntimeException e) {
                throw new DataMigrationException(failedStatementMessage(queries, i, untracked, e), e);
            }

            listener.queryEnd(ctx);
            ctx.query(null);
        }

        listener.queriesEnd(ctx);
    }

    /**
     * [#20829] A message describing a failed statement of a migration.
     */
    private final String failedStatementMessage(Query[] queries, int index, boolean untracked, RuntimeException e) {
        String source = untracked ? null : source(queries[index]);

        return "Statement " + (index + 1) + " of " + queries.length
            + (untracked ? " reverting untracked objects" : "")
            + " failed"
            + (source != null ? " (" + source + ")" : "")
            + ":\n  " + dsl().renderInlined(queries[index])
            + "\nCause: " + e.getMessage();
    }

    /**
     * [#20829] The commit and file that a migration query originates from, or
     * <code>null</code> if this can't be determined.
     * <p>
     * This is computed only when a query fails, so it can afford to re-generate
     * and re-parse the migration's queries.
     */
    private final String source(Query query) {
        try {
            Files files = from().migrateTo(to());

            // Queries generated from SCHEMA files
            List<GeneratedQuery> generated = new ArrayList<>();
            ((VersionImpl) files.from()).migrateTo(files.to(), generated);

            for (GeneratedQuery g : generated)
                if (g.file() != null && g.query().equals(query))
                    return source(g.file());

            // Queries of INCREMENT, DECREMENT, and SCRIPT files
            for (File file : files) {
                if (file.content() == null)
                    continue;

                switch (file.type()) {
                    case INCREMENT:
                    case DECREMENT:
                        // Parse like VersionImpl.apply() does, using the version's context
                        for (Query q : ((VersionImpl) files.to()).ctx.parser().parse(file.content()).queries())
                            if (q.equals(query))
                                return source(file);

                        break;

                    case SCRIPT:
                        if (new IgnoreQuery(file.content(), ((VersionImpl) files.to()).ctx.configuration()).equals(query))
                            return source(file);

                        break;
                }
            }
        }

        // The failure is reported regardless of whether its source can be determined
        catch (RuntimeException e) {
            if (log.isDebugEnabled())
                log.debug("Could not determine the source of a failed migration query", e);
        }

        return null;
    }

    private final String source(File file) {
        for (Commit commit : commits())
            if (commit.delta().contains(file))
                return "commit: " + commit.id() + ", file: " + file.path();

        return "file: " + file.path();
    }

    /**
     * Initialise the underlying {@link Configuration} with the jOOQ Migrations
     * History.
     */
    final void init() {
        history.init();

        // [#9684] Don't create a MigrationContext just for this, as that compares the entire actual and expected schemas
        if (TRUE.equals(settings().isMigrationSchemataCreateSchemaIfNotExists()))
            for (Schema schema : history.schemas())
                dsl().createSchemaIfNotExists(schema).execute();
    }

    final Commit currentCommit() {
        HistoryRecord currentRecord = history.currentHistoryRecord(true);

        if (currentRecord == null) {
            return to().root();
        }
        else {
            Commit result = commits().get(currentRecord.getMigratedTo());

            if (result == null)
                throw new DataMigrationVerificationException("CommitProvider did not provide a current version for " + currentRecord.getMigratedTo());

            return result;
        }
    }

    private static final void runWithoutTransaction(ContextTransactionalRunnable runnable) {
        try {
            runnable.run();
        }
        catch (RuntimeException | Error e) {
            throw e;
        }
        catch (Throwable e) {
            throw new DataMigrationException("Exception during migration", e);
        }
    }

    private final void run(final ContextTransactionalRunnable runnable) {
        try {

            // [#9684] Without a transaction, all statements are auto-committed, similar to
            //          dialects where DDL statements commit implicitly.
            if (NO_SUPPORT_DDL_IN_TRANSACTION.contains(dsl().dialect()))
                runWithoutTransaction(runnable);
            else
                dsl().transaction(runnable);
        }
        catch (DataMigrationRedoLogException e) {
            try {

                // [#9506] Make sure history record is re-created in case it was rolled back.
                // [#20822] The record may have been committed implicitly in an earlier state,
                //          e.g. MIGRATING, by DDL statements, in case of which it must be
                //          updated, rather than re-inserted with the same ID.
                HistoryRecord record = history.historyCtx
                    .selectFrom(HISTORY)
                    .where(HISTORY.ID.eq(e.record.getId()))
                    .fetchOne();

                e.record.touched(true);

                if (record == null) {

                    // [#20954] Some dialects (e.g. SQL Server) don't allow for inserting explicit values into identity
                    //          columns, so let the database generate a new ID, unless it was generated by createRecord()
                    if (!NO_SUPPORT_SEQUENTIAL_IDENTITY.contains(dsl().dialect()))
                        e.record.touched(HISTORY.ID, false);

                    e.record.insert();
                }

                // [#9684] Some dialects don't allow for updating primary key columns, even if the value doesn't change
                else {
                    e.record.touched(HISTORY.ID, false);
                    e.record.update();
                }
            }
            catch (DataAccessException s) {
                e.addSuppressed(s);
            }

            // [#20824] Errors are propagated as they are, once the failure is recorded
            if (e.getCause() instanceof Error r) {
                for (Throwable s : e.getSuppressed())
                    r.addSuppressed(s);

                throw r;
            }

            // [#20828] Don't expose the internal redo log exception to users
            DataMigrationException r = e.getCause() instanceof DataMigrationException d
                ? d
                : new DataMigrationException("Exception during migration", e.getCause());

            for (Throwable s : e.getSuppressed())
                r.addSuppressed(s);

            throw r;
        }
        catch (DataMigrationException e) {
            throw e;
        }
        catch (Exception e) {
            throw new DataMigrationException("Exception during migration", e);
        }
    }

    @Override
    public final void logHistory() {
        withProperties(this::logHistory0);
    }

    private final void logHistory0() {
        List<HistoryVersion> versions = history == null ? emptyList() : collect(() -> history.iterator());

        if (versions.isEmpty()) {
            log.info("No migration history available yet");
        }
        else {
            log.info("Migration history");

            for (HistoryVersion version : versions.subList(
                Math.max(0, versions.size() - 5),
                versions.size()
            )) {
                log(version);
            }
        }
    }

    static final void log(HistoryVersion version) {
        log.info("  " + string(version.migratedAt()) + " - Version: " + string(version.version()));

        if (version.version().parents().size() > 1) {
            log.info("  Merged parents: ");

            for (Version p : version.version().parents())
                log.info("  - " + string(p));
        }
    }

    private static final String string(Instant instant) {
        if (instant == null)
            return "0000-00-00T00:00:00.000Z";
        else
            return StringUtils.rightPad(instant.toString(), 24);
    }

    private static final String string(Version version) {
        return version.id() + (!isEmpty(version.message()) ? " (" + version.message() + ")" : "");
    }

    @Override
    public final String export() {
        return withProperties(this::export0);
    }

    /**
     * [#20850] Export this migration as SQL.
     */
    private final String export0() {
        DSLContext render = configuration().derive(SettingsTools.clone(configuration().settings()).withRenderFormatted(true)).dsl();
        Map<String, List<File>> listenerScripts = commits() instanceof CommitsImpl c ? c.listenerScripts : emptyMap();
        StringBuilder sb = new StringBuilder();

        sb.append("-- jOOQ Migrations export\n");
        sb.append("-- From: ").append(from().id()).append('\n');
        sb.append("-- To:   ").append(to().id()).append('\n');
        sb.append("--\n");
        sb.append("-- This export contains the statements that the migration would execute, in execution order.\n");
        sb.append("-- It doesn't record the migration in the migration history. After executing it manually,\n");
        sb.append("-- set a baseline at version ").append(to().id()).append(", e.g. using Migration.baseline().\n");

        for (MigrationConflict conflict : conflicts())
            sb.append("--\n-- WARNING: Conflict, which prevents the migration from executing: ").append(conflict.message().replace("\n", "\n--   ")).append('\n');

        Queries revert = revertUntracked();
        boolean revertUntracked = TRUE.equals(configuration().settings().isMigrationRevertUntracked());

        if (revert.queries().length > 0 && !revertUntracked) {
            sb.append("--\n-- WARNING: There are untracked changes, which prevent the migration from executing:\n");

            for (Query q : untracked())
                sb.append("--   ").append(render.renderInlined(q).replace("\n", "\n--   ")).append(";\n");
        }

        sb.append('\n');
        export(sb, render, listenerScripts, "migrationStart");

        if (revertUntracked && revert.queries().length > 0) {
            sb.append("-- Revert untracked changes\n");
            export(sb, render, listenerScripts, revert.queries(), false);
        }

        Query[] queries = queries().queries();

        if (queries.length == 0)
            sb.append("-- No statements to execute\n\n");
        else
            export(sb, render, listenerScripts, queries, true);

        export(sb, render, listenerScripts, "migrationEnd");
        return sb.toString();
    }

    private final void export(StringBuilder sb, DSLContext render, Map<String, List<File>> listenerScripts, Query[] queries, boolean sources) {
        if (queries.length == 0)
            return;

        export(sb, render, listenerScripts, "queriesStart");

        for (Query query : queries) {
            export(sb, render, listenerScripts, "queryStart");
            String source = sources ? source(query) : null;

            if (source != null)
                sb.append("-- ").append(source).append('\n');

            sb.append(render.renderInlined(query)).append(";\n\n");
            export(sb, render, listenerScripts, "queryEnd");
        }

        export(sb, render, listenerScripts, "queriesEnd");
    }

    private final void export(StringBuilder sb, DSLContext render, Map<String, List<File>> listenerScripts, String event) {
        for (File file : listenerScripts.getOrDefault(event, emptyList())) {
            String content = MigrationProperties.substitute(configuration(), file.path(), file.content()).trim();

            sb.append("-- Listener script (").append(event).append("): ").append(file.path()).append('\n');
            sb.append(content);

            // A terminator after a trailing line comment would be commented out
            if (!content.endsWith(";"))
                sb.append(content.substring(content.lastIndexOf('\n') + 1).contains("--") ? "\n;" : ";");

            sb.append("\n\n");
        }
    }

    @Override
    public final void logPending() {
        Query[] q = queries().queries();
        log.info("Pending queries from " + from().id() + " to " + to().id() + ": " + (q.length == 0 ? "none" : ""));
        log(q);

        List<MigrationConflict> c = conflicts();
        if (!c.isEmpty()) {
            log.warn("Conflicts from " + from().id() + " to " + to().id() + ":");

            for (MigrationConflict conflict : c)
                log.warn("  " + conflict.message());
        }
    }

    @Override
    public final void logUntracked() {
        Query[] q = untracked().queries();
        log.info("Untracked changes at " + from().id() + ": " + (q.length == 0 ? "none" : ""));
        log(q);

        if (q.length > 0) {
            log.info("Revert changes with:");
            log(revertUntracked().queries());
        }
    }

    static final void log(Query[] queries) {
        for (int i = 0; i < queries.length; i++)
            log.info(queries[i]);
    }

    // -------------------------------------------------------------------------
    // The Object API
    // -------------------------------------------------------------------------

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();

        sb.append("-- Migration\n--   From: ").append(from().id()).append("\n")
          .append("--   To  : ").append(to().id()).append("\n")
          .append(queries());

        return sb.toString();
    }
}
