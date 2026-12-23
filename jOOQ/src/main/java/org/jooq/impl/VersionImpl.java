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

import static java.lang.Boolean.TRUE;
import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static org.jooq.impl.DSL.createSchema;
import static org.jooq.impl.DSL.createSchemaIfNotExists;
import static org.jooq.impl.MigrationConflicts.ignoresConflicts;
import static org.jooq.impl.Tools.anyMatch;
import static org.jooq.impl.Tools.map;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

import org.jooq.Configuration;
import org.jooq.DSLContext;
import org.jooq.File;
import org.jooq.Meta;
import org.jooq.Queries;
import org.jooq.Query;
import org.jooq.Source;
import org.jooq.Version;
import org.jooq.conf.InterpreterSearchSchema;
import org.jooq.conf.MigrationSchema;
import org.jooq.exception.DataMigrationVerificationException;
import org.jooq.impl.MigrationConflicts.GeneratedQuery;

/**
 * @author Lukas Eder
 */
final class VersionImpl extends AbstractNode<Version> implements Version {

    final DSLContext   ctx;
    final Meta         meta;
    final List<Parent> parents;

    /**
     * [#20807] [#9645] The file that produced this version, if any.
     */
    final File         file;

    private VersionImpl(Configuration configuration, String id, Meta meta, Version root, List<Parent> parents) {
        this(configuration, id, meta, root, parents, null);
    }

    private VersionImpl(Configuration configuration, String id, Meta meta, Version root, List<Parent> parents, File file) {
        super(configuration, id, null, null, root);

        this.ctx = configuration.dsl();
        this.meta = init(ctx, meta);
        this.parents = parents;
        this.file = file;
    }

    private static final Meta init(DSLContext ctx, Meta meta) {
        Meta result = meta;

        if (result == null)
            result = ctx.meta("");

        MigrationSchema ds = ctx.settings().getMigrationDefaultSchema();
        if (ds != null)
            result = result.apply(createSchemaIfNotExists(MigrationImpl.schema(ds)));

        return result;
    }

    VersionImpl(Configuration configuration, String id, Meta meta, Version root, Version parent, Queries queries) {
        this(configuration, id, meta, root, Arrays.asList(new Parent((VersionImpl) parent, queries)));
    }

    VersionImpl(Configuration configuration, String id, Meta meta, Version root, Version[] parents) {
        this(configuration, id, meta, root, wrap(parents));
    }

    /**
     * Create the root {@link Version}.
     */
    VersionImpl(Configuration configuration, String id) {
        this(configuration, id, null, null, asList());
    }

    private static List<Parent> wrap(Version[] parents) {
        return map(parents, p -> new Parent((VersionImpl) p, null));
    }

    @Override
    public final Meta meta() {
        return meta;
    }

    @Override
    public final List<Version> parents() {
        return new AbstractList<Version>() {
            @Override
            public Version get(int index) {
                return parents.get(index).version;
            }

            @Override
            public int size() {
                return parents.size();
            }
        };
    }

    @Override
    public final Version apply(String newId, Query... migration) {
        return apply(newId, ctx.queries(migration));
    }

    @Override
    public final Version apply(String newId, Collection<? extends Query> migration) {
        return apply(newId, ctx.queries(migration));
    }

    @Override
    public final Version apply(String newId, String migration) {
        return apply(newId, migration, null);
    }

    @Override
    public final Version apply(String newId, Queries migration) {
        return apply(newId, migration, null);
    }

    /**
     * [#9645] Apply a migration that has been produced by a {@link File}.
     */
    final Version apply(String newId, String migration, File newFile) {
        return apply(newId, ctx.parser().parse(migration), newFile);
    }

    /**
     * [#9645] Apply a migration that has been produced by a {@link File}.
     */
    final Version apply(String newId, Queries migration, File newFile) {
        Interpreter interpreter = new Interpreter(meta().configuration());
        interpreter.accept(meta().ddl());
        Queries resolved = interpreter.accept(migration);

        return new VersionImpl(ctx.configuration(), newId, interpreter.meta(), root, asList(new Parent(this, resolved)), newFile);
    }

    /**
     * [#9645] The {@link File} containing a query of the migration from an
     * ancestor version to this version, or <code>null</code>, if there's no such
     * file, e.g. because the query was generated from
     * {@link org.jooq.ContentType#SCHEMA} files.
     */
    final File file(Version ancestor, Query query) {
        VersionImpl subgraph = subgraphTo((VersionImpl) ancestor);
        return subgraph == null ? null : subgraph.file(query);
    }

    private final File file(Query query) {
        for (Parent parent : parents) {
            File result = parent.version.file(query);

            if (result != null)
                return result;

            if (parent.queries != null)
                for (Query q : parent.queries)
                    if (q.equals(query))
                        return file;
        }

        return null;
    }

    @Override
    public final Queries migrateTo(Version version) {
        return migrateTo(version, null);
    }

    /**
     * Produce a migration to a new version, collecting the queries that have
     * been generated from {@link org.jooq.ContentType#SCHEMA} files using
     * {@link Meta#migrateTo(Meta)} (as opposed to having been requested
     * explicitly by the user).
     *
     * @param generated The list collecting generated queries, or
     *            <code>null</code> if generated queries needn't be collected.
     */
    final Queries migrateTo(Version version, List<GeneratedQuery> generated) {
        if (equals(version))
            return ctx.queries();

        VersionImpl subgraph = ((VersionImpl) version).subgraphTo(this);

        if (subgraph == null)





                // [#9684] Name the correct setting, and the Maven property
                throw new DataMigrationVerificationException("No forward path available between versions " + id() + " and " + version.id() + ". Undo migrations must be enabled explicitly with Settings.migrationAllowUndo (Maven: jooq.migrate.allowUndo).");

        return migrateTo(subgraph, ctx.queries(), generated);
    }

    private final VersionImpl subgraphTo(VersionImpl ancestor) {
        List<Parent> list = null;

        for (Parent parent : parents) {
            if (parent.version.equals(ancestor)) {
                if (list == null)
                    list = new ArrayList<>();

                list.add(new Parent(new VersionImpl(ctx.configuration(), parent.version.id(), parent.version.meta, root, emptyList(), parent.version.file), parent.queries));
            }
            else {
                VersionImpl p = parent.version.subgraphTo(ancestor);

                if (p != null) {
                    if (list == null)
                        list = new ArrayList<>();

                    list.add(new Parent(p, parent.queries));
                }
            }
        }

        return list == null ? null : new VersionImpl(ctx.configuration(), id(), meta, root, list, file);
    }

    private final Queries migrateTo(VersionImpl target, Queries result, List<GeneratedQuery> generated) {
        if (!target.forceApply())
            return generated(meta().migrateTo(target.meta()), target.fileInSubgraph(), target.ignoresConflictsInSubgraph(), generated);

        // TODO: Avoid recursion here, and iterate, instead
        for (Parent parent : target.parents) {
            result = migrateTo(parent.version, result, generated);

            if (parent.queries != null)
                result = result.concat(parent.queries);
            else
                result = result.concat(generated(parent.version.meta().migrateTo(target.meta()), target.file, ignoresConflicts(target.file), generated));
        }

        return result;
    }

    private static final Queries generated(Queries queries, File file, boolean ignoreConflicts, List<GeneratedQuery> generated) {
        if (generated != null)
            for (Query query : queries)
                generated.add(new GeneratedQuery(query, file, ignoreConflicts));

        return queries;
    }

    /**
     * [#20807] The {@link org.jooq.ContentType#SCHEMA} file that produced a
     * subgraph produced by {@link #subgraphTo(VersionImpl)}, if the subgraph
     * consists of only a single version on top of its leaf versions, or
     * <code>null</code> if the file can't be attributed unambiguously.
     */
    private final File fileInSubgraph() {
        for (Parent parent : parents)
            if (!parent.version.parents.isEmpty())
                return null;

        return file;
    }

    /**
     * [#20807] Whether all the versions in a subgraph produced by
     * {@link #subgraphTo(VersionImpl)} have been produced by
     * {@link org.jooq.ContentType#SCHEMA} files that ignore conflicts.
     * <p>
     * The subgraph's leaf versions (the version from which a migration starts)
     * are not taken into account.
     */
    private final boolean ignoresConflictsInSubgraph() {
        if (parents.isEmpty())
            return true;
        else if (!ignoresConflicts(file))
            return false;

        for (Parent parent : parents)
            if (!parent.version.ignoresConflictsInSubgraph())
                return false;

        return true;
    }

    private final boolean forceApply() {
        return anyMatch(parents, p -> p.queries != null || p.version.forceApply());
    }

    @Override
    public final Version commit(String newId, String... newMeta) {
        return commit(newId, ctx.meta(newMeta));
    }

    @Override
    public final Version commit(String newId, Source... newMeta) {
        return commit(newId, ctx.meta(newMeta));
    }

    @Override
    public final Version commit(String newId, Meta newMeta) {
        return new VersionImpl(ctx.configuration(), newId, newMeta, root, new Version[] { this });
    }

    final Version commit(String newId, Meta newMeta, Queries migration) {
        return new VersionImpl(ctx.configuration(), newId, newMeta, root, this, migration);
    }

    /**
     * [#20807] Commit a new {@link Meta} representation that has been produced
     * by a {@link org.jooq.ContentType#SCHEMA} file.
     */
    final Version commit(String newId, Meta newMeta, File newFile) {
        return new VersionImpl(ctx.configuration(), newId, newMeta, root, wrap(new Version[] { this }), newFile);
    }

    @Override
    public final Version merge(String newId, Version with) {
        Meta m = commonAncestor(with).meta();
        return new VersionImpl(ctx.configuration(), newId, m.apply(m.migrateTo(meta()).concat(m.migrateTo(with.meta()))), root, new Version[] { this, with });
    }

    @Override
    public int hashCode() {
        final int prime = 31;
        int result = 1;
        result = prime * result + id().hashCode();
        return result;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj)
            return true;
        if (obj == null)
            return false;
        if (getClass() != obj.getClass())
            return false;
        VersionImpl other = (VersionImpl) obj;
        if (!id().equals(other.id()))
            return false;
        return true;
    }

    @Override
    public String toString() {
        return "-- Version: " + id() + "\n" + meta();
    }

    private static final record Parent(VersionImpl version, Queries queries) {
        @Override
        public String toString() {
            return version.toString();
        }
    }
}
