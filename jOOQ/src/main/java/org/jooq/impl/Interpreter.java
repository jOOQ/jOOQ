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
// ...
// ...
import static org.jooq.SQLDialect.CLICKHOUSE;
import static org.jooq.SQLDialect.H2;
import static org.jooq.SQLDialect.MARIADB;
// ...
import static org.jooq.SQLDialect.MYSQL;
// ...
import static org.jooq.TableOptions.TableType.MATERIALIZED_VIEW;
import static org.jooq.TableOptions.TableType.VIEW;
import static org.jooq.conf.InterpreterWithMetaLookups.THROW_ON_FAILURE;
import static org.jooq.conf.SettingsTools.interpreterLocale;
import static org.jooq.impl.AbstractName.NO_NAME;
import static org.jooq.impl.ConstraintType.FOREIGN_KEY;
import static org.jooq.impl.ConstraintType.PRIMARY_KEY;
import static org.jooq.impl.DSL.name;
import static org.jooq.impl.DSL.schema;
import static org.jooq.impl.FieldsImpl.internalFieldsRow0;
import static org.jooq.impl.QOM.Cascade.CASCADE;
import static org.jooq.impl.QOM.Cascade.RESTRICT;
import static org.jooq.impl.SQLDataType.VARCHAR;
import static org.jooq.impl.Tools.allMatch;
import static org.jooq.impl.Tools.anyMatch;
import static org.jooq.impl.Tools.map;
import static org.jooq.impl.Tools.normaliseNameCase;
import static org.jooq.impl.Tools.reverseIterable;
import static org.jooq.tools.StringUtils.defaultIfNull;

import java.util.AbstractList;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

import org.jooq.Catalog;
import org.jooq.Check;
import org.jooq.Comment;
import org.jooq.Condition;
import org.jooq.Configuration;
import org.jooq.Constraint;
import org.jooq.DataType;
import org.jooq.Delete;
import org.jooq.Domain;
import org.jooq.EnumType;
import org.jooq.Field;
import org.jooq.ForeignKey;
import org.jooq.Generator;
import org.jooq.Index;
import org.jooq.Insert;
import org.jooq.Merge;
import org.jooq.Meta;
import org.jooq.Name;
import org.jooq.Named;
import org.jooq.Nullability;
import org.jooq.OrderField;
import org.jooq.Param;
// ...
import org.jooq.Queries;
import org.jooq.Query;
import org.jooq.Record;
import org.jooq.SQLDialect;
import org.jooq.Schema;
import org.jooq.Select;
import org.jooq.Sequence;
import org.jooq.SortField;
import org.jooq.SortOrder;
import org.jooq.Statement;
// ...
import org.jooq.Table;
import org.jooq.TableElement;
import org.jooq.TableField;
import org.jooq.TableOptions;
import org.jooq.TableOptions.TableType;
// ...
// ...
// ...
// ...
import org.jooq.Type;
import org.jooq.UDT;
import org.jooq.UniqueKey;
import org.jooq.Update;
import org.jooq.conf.InterpreterNameLookupCaseSensitivity;
import org.jooq.conf.InterpreterQuotedNames;
import org.jooq.conf.InterpreterSearchSchema;
import org.jooq.exception.DataAccessException;
import org.jooq.exception.DataDefinitionException;
import org.jooq.impl.DefaultParseContext.IgnoreQuery;
import org.jooq.impl.QOM.Cascade;
import org.jooq.impl.QOM.CycleOption;
import org.jooq.impl.QOM.ForeignKeyRule;
import org.jooq.impl.QOM.GenerationMode;
import org.jooq.impl.QOM.RefreshMaterializedView;
import org.jooq.impl.QOM.SetConstraints;
import org.jooq.impl.QOM.TableScope;
import org.jooq.tools.JooqLogger;

@SuppressWarnings({ "rawtypes", "unchecked" })
final class Interpreter {

    private static final JooqLogger                              log                       = JooqLogger.getLogger(Interpreter.class);

    // [#10214] Dialects where a DATABASE is what jOOQ calls a SCHEMA, see also MetaImpl.INVERSE_SCHEMA_CATALOG
    private static final Set<SQLDialect>                         DATABASE_IS_SCHEMA        = SQLDialect.supportedBy(CLICKHOUSE, MARIADB, MYSQL);

    // [#21104] Dialects where changing a column's data type is known to drop its DEFAULT expression
    private static final Set<SQLDialect>                         NO_SUPPORT_RETAIN_DEFAULT = SQLDialect.supportedBy(H2, MARIADB, MYSQL);






    private final Configuration                                  configuration;
    private final InterpreterNameLookupCaseSensitivity           caseSensitivity;
    private final Locale                                         locale;
    private final List<MutableCatalog>                           catalogs                  = new MutableNamedList<>();
    private final MutableCatalog                                 defaultCatalog;
    private final MutableSchema                                  defaultSchema;
    private MutableSchema                                        currentSchema;
    private final MutableSchema                                  publicSchema;
    private boolean                                              delayForeignKeyDeclarations;
    private final Deque<DelayedForeignKey>                       delayedForeignKeyDeclarations;
    private transient Query                                      currentQuery;

    // Caches
    private final Map<Name, MutableCatalog.InterpretedCatalog>   interpretedCatalogs       = new HashMap<>();
    private final Map<Name, MutableSchema.InterpretedSchema>     interpretedSchemas        = new HashMap<>();
    private final Map<Name, MutableTable.InterpretedTable>       interpretedTables         = new HashMap<>();
    private final Map<Name, UniqueKeyImpl<Record>>               interpretedUniqueKeys     = new HashMap<>();
    private final Map<Name, ReferenceImpl<Record, ?>>            interpretedForeignKeys    = new HashMap<>();
    private final Map<Name, Index>                               interpretedIndexes        = new HashMap<>();
    private final Map<Name, MutableUDT.InterpretedUDT>           interpretedTypes          = new HashMap<>();
    private final Map<Name, MutableDomain.InterpretedDomain>     interpretedDomains        = new HashMap<>();
    private final Map<Name, MutableSequence.InterpretedSequence> interpretedSequences      = new HashMap<>();









    Interpreter(Configuration configuration) {
        this.configuration = configuration;
        this.delayForeignKeyDeclarations = TRUE.equals(configuration.settings().isInterpreterDelayForeignKeyDeclarations());
        this.delayedForeignKeyDeclarations = new ArrayDeque<>();
        this.caseSensitivity = caseSensitivity(configuration);
        this.locale = interpreterLocale(configuration.settings());
        this.defaultCatalog = new MutableCatalog(NO_NAME);
        this.catalogs.add(defaultCatalog);
        this.defaultSchema = new MutableSchema(NO_NAME, defaultCatalog, true);
        this.publicSchema = new MutableSchema(NO_NAME, defaultCatalog, false);
    }

    final Meta meta() {
        applyDelayedForeignKeys();

        return new AbstractMeta(configuration) {

            @Override
            final AbstractMeta filtered0(Predicate<? super Catalog> catalogFilter, Predicate<? super Schema> schemaFilter) {
                return this;
            }

            @Override
            final List<Catalog> getCatalogs0() throws DataAccessException {
                return map(catalogs, c -> c.interpretedCatalog());
            }









        };
    }

    // -------------------------------------------------------------------------
    // Interpretation logic
    // -------------------------------------------------------------------------

    /**
     * Interpret queries.
     *
     * @return The {@link #resolve(Query)}'d queries.
     */
    final Queries accept(Queries queries) {
        List<Query> result = new ArrayList<>();

        for (Query query : queries) {
            result.add(resolve(query));
            accept(query);
        }

        return configuration.dsl().queries(result);
    }

    /**
     * [#9645] Resolve a query's references to existing objects, such that they
     * contain the objects' definitions in the current state of the
     * interpretation.
     * <p>
     * A query's references may contain only a name, e.g. if the query was
     * parsed. This is sufficient to interpret or render most queries, which
     * are returned as they are. But some
     * {@link Query#compoundStatements(Configuration)} depend on the complete
     * definition of the objects that they re-create.
     * <p>
     * This must be called prior to {@link #accept(Query)}.
     */
    final Query resolve(Query query) {
        currentQuery = query;






        return query;
    }





























    final void accept(Query query) {
        currentQuery = query;
        invalidateCaches();

        if (log.isDebugEnabled())
            log.debug(query);

        if (query instanceof CreateDatabaseImpl q)
            accept0(q);
        else if (query instanceof AlterDatabaseImpl q)
            accept0(q);
        else if (query instanceof DropDatabaseImpl q)
            accept0(q);

        else if (query instanceof CreateSchemaImpl q)
            accept0(q);
        else if (query instanceof AlterSchemaImpl q)
            accept0(q);
        else if (query instanceof DropSchemaImpl q)
            accept0(q);

        else if (query instanceof CreateTableImpl q)
            accept0(q);
        else if (query instanceof AlterTableImpl q)
            accept0(q);
        else if (query instanceof DropTableImpl q)
            accept0(q);
        else if (query instanceof TruncateImpl<?> q)
            accept0(q);

        else if (query instanceof CreateViewImpl<?> q)
            accept0(q);
        else if (query instanceof AlterViewImpl q)
            accept0(q);
        else if (query instanceof DropViewImpl q)
            accept0(q);

        else if (query instanceof CreateSequenceImpl q)
            accept0(q);
        else if (query instanceof AlterSequenceImpl<?> q)
            accept0(q);
        else if (query instanceof DropSequenceImpl q)
            accept0(q);

        else if (query instanceof CreateIndexImpl q)
            accept0(q);
        else if (query instanceof AlterIndexImpl q)
            accept0(q);
        else if (query instanceof DropIndexImpl q)
            accept0(q);

        else if (query instanceof CreateTypeImpl q)
            accept0(q);
        else if (query instanceof AlterTypeImpl q)
            accept0(q);
        else if (query instanceof DropTypeImpl q)
            accept0(q);

        else if (query instanceof CreateDomainImpl<?> q)
            accept0(q);
        else if (query instanceof AlterDomainImpl<?> q)
            accept0(q);
        else if (query instanceof DropDomainImpl q)
            accept0(q);












        else if (query instanceof CommentOnImpl q)
            accept0(q);

        // TODO: Add support for catalogs
        // else if (query instanceof SetCatalog q)
        //     accept0(q);
        else if (query instanceof SetSchema q)
            accept0(q);

        // The interpreter cannot handle DML statements. We're ignoring these for now.
        else if (query instanceof Select)
            ;
        else if (query instanceof Update)
            ;
        else if (query instanceof Insert)
            ;
        else if (query instanceof Delete)
            ;
        else if (query instanceof Merge)
            ;
        else if (query instanceof SetConstraints)
            ;
        else if (query instanceof RefreshMaterializedView)
            ;

        // [#20853] Session settings don't affect the schema
        else if (query instanceof QOM.SetLockTimeout)
            ;

        else if (query instanceof SetCommand q)
            accept0(q);

        // [#12538] E.g. if comments are retained, or SET commands are ignored
        else if (query instanceof IgnoreQuery)
            ;

        else
            throw unsupportedQuery(query);
    }

    private final void invalidateCaches() {
        interpretedCatalogs.clear();
        interpretedSchemas.clear();
        interpretedTables.clear();
        interpretedUniqueKeys.clear();
        interpretedForeignKeys.clear();
        interpretedIndexes.clear();
        interpretedSequences.clear();



    }

    private final boolean databaseIsSchema() {
        return DATABASE_IS_SCHEMA.contains(defaultIfNull(configuration.settings().getInterpreterDialect(), configuration.dialect()));
    }

    private static final Schema databaseAsSchema(Catalog catalog) {
        return schema(catalog.getUnqualifiedName());
    }

    private final void accept0(CreateDatabaseImpl query) {
        Catalog catalog = query.$database();

        if (databaseIsSchema()) {
            accept0((CreateSchemaImpl) (query.$ifNotExists()
                ? configuration.dsl().createSchemaIfNotExists(databaseAsSchema(catalog))
                : configuration.dsl().createSchema(databaseAsSchema(catalog))
            ));

            return;
        }

        if (getCatalog(catalog, false, false) != null) {
            if (!query.$ifNotExists() && throwIfMetaLookupFails())
                throw alreadyExists(catalog);

            return;
        }

        getCatalog(catalog, true, false);
    }

    private final void accept0(AlterDatabaseImpl query) {
        Catalog catalog = query.$database();

        if (databaseIsSchema()) {
            AlterSchemaImpl s = (AlterSchemaImpl) (query.$ifExists()
                ? configuration.dsl().alterSchemaIfExists(databaseAsSchema(catalog))
                : configuration.dsl().alterSchema(databaseAsSchema(catalog))
            );

            accept0(query.$renameTo() != null ? s.renameTo(databaseAsSchema(query.$renameTo())) : s);
            return;
        }

        MutableCatalog oldCatalog = getCatalog(catalog, false, !query.$ifExists());
        if (oldCatalog == null)
            return;
        else if (oldCatalog == defaultCatalog)
            throw exception("Cannot alter the default catalog");

        if (query.$renameTo() != null) {
            Catalog renameTo = query.$renameTo();

            if (getCatalog(renameTo, false, false) != null)
                if (throwIfMetaLookupFails())
                    throw alreadyExists(renameTo);
                else
                    return;

            oldCatalog.name((UnqualifiedName) renameTo.getUnqualifiedName());
        }
        else
            throw unsupportedQuery(query);
    }

    private final void accept0(DropDatabaseImpl query) {
        Catalog catalog = query.$database();

        // [#10214] DROP DATABASE has no CASCADE / RESTRICT clause. Dialects
        //          drop all contents unconditionally.
        if (databaseIsSchema()) {
            accept0(((DropSchemaImpl) (query.$ifExists()
                ? configuration.dsl().dropSchemaIfExists(databaseAsSchema(catalog))
                : configuration.dsl().dropSchema(databaseAsSchema(catalog))
            )).cascade());

            return;
        }

        MutableCatalog mutableCatalog = getCatalog(catalog, false, !query.$ifExists());
        if (mutableCatalog == null)
            return;
        else if (mutableCatalog == defaultCatalog)
            throw exception("Cannot drop the default catalog");

        if (currentSchema != null && currentSchema.catalog == mutableCatalog)
            currentSchema = null;

        // Removing the catalog from the MutableNamedList cascades to all of its schemas
        drop(catalogs, mutableCatalog);
    }

    private final void accept0(CreateSchemaImpl query) {
        Schema schema = query.$schema();

        if (getSchema(schema, false, false) != null) {
            if (!query.$ifNotExists() && throwIfMetaLookupFails())
                throw alreadyExists(schema);

            return;
        }

        getSchema(schema, true);
    }

    private final void accept0(AlterSchemaImpl query) {
        Schema schema = query.$schema();

        MutableSchema oldSchema = getSchema(schema, false, !query.$ifExists());
        if (oldSchema == null)
            return;

        if (query.$renameTo()  != null) {
            Schema renameTo = query.$renameTo();

            if (getSchema(renameTo, false, false) != null)
                if (throwIfMetaLookupFails())
                    throw alreadyExists(renameTo);
                else
                    return;

            oldSchema.name((UnqualifiedName) renameTo.getUnqualifiedName());
            return;
        }
        else
            throw unsupportedQuery(query);
    }

    private final void accept0(DropSchemaImpl query) {
        Schema schema = query.$schema();
        MutableSchema mutableSchema = getSchema(schema, false, !query.$ifExists());

        if (mutableSchema == null)
            return;
        else if (mutableSchema.isEmpty() || query.$cascade() == Cascade.CASCADE)
            mutableSchema.catalog.schemas.remove(mutableSchema);
        else
            throw schemaNotEmpty(schema);
    }

    private final void accept0(CreateTableImpl query) {
        Table<?> table = query.$table();
        MutableSchema schema = getSchema(table.getSchema(), true);

        // TODO We're doing this all the time. Can this be factored out without adding too much abstraction?
        MutableTable existing = schema.table(table, false);
        if (existing != null) {
            if (!query.$ifNotExists() && throwIfMetaLookupFails())
                throw alreadyExists(table, existing);

            return;
        }

        MutableTable mt = newTable(
            table,
            schema,
            query.$columns(),
            query.$select(),
            query.$comment(),
            query.$tableScope() == TableScope.GLOBAL_TEMPORARY
                ? TableOptions.globalTemporaryTable(query.$onCommit())
                : query.$tableScope() == TableScope.LOCAL_TEMPORARY
                ? TableOptions.localTemporaryTable()
                : query.$tableScope() == TableScope.TEMPORARY
                ? TableOptions.temporaryTable(query.$onCommit())
                : TableOptions.table()
        );

        for (Constraint constraint : query.$constraints())
            addConstraint(query, constraint, mt);

        for (Index index : query.$indexes()) {
            IndexImpl impl = (IndexImpl) index;
            mt.indexes.add(new MutableIndex((UnqualifiedName) impl.getUnqualifiedName(), mt, mt.sortFields(asList(impl.$fields())), impl.$unique(), impl.$where()));
        }






    }

    private final void addForeignKey(MutableTable mt, QOM.ForeignKey foreignKey) {
        if (delayForeignKeyDeclarations)
            delayForeignKey(mt, foreignKey);
        else
            addForeignKey0(mt, foreignKey);
    }

    private static class DelayedForeignKey {
        final MutableTable   table;
        final QOM.ForeignKey constraint;

        DelayedForeignKey(MutableTable mt, QOM.ForeignKey constraint) {
            this.table = mt;
            this.constraint = constraint;
        }
    }

    private final void delayForeignKey(MutableTable mt, QOM.ForeignKey foreignKey) {
        delayedForeignKeyDeclarations.add(new DelayedForeignKey(mt, foreignKey));
    }

    private final void applyDelayedForeignKeys() {
        Iterator<DelayedForeignKey> it = delayedForeignKeyDeclarations.iterator();

        while (it.hasNext()) {
            DelayedForeignKey key = it.next();
            addForeignKey0(key.table, key.constraint);
            it.remove();
        }
    }

    private final void addForeignKey0(MutableTable mt, QOM.ForeignKey key) {
        MutableSchema ms = getSchema(key.$referencesTable().getSchema());
        MutableTable mrf = ms.table(key.$referencesTable(), true);
        MutableUniqueKey mu = null;

        if (mrf == null)
            if (throwIfMetaLookupFails())
                throw notExists(key.$referencesTable());
            else
                return;

        List<MutableField> mfs = mt.fields(key.$fields(), true);
        List<MutableField> mrfs = mrf.fields(key.$referencesFields(), true);

        if (!mrfs.isEmpty())
            mu = mrf.uniqueKey(mrfs);
        else if (mrf.primaryKey != null && mrf.primaryKey.fields.size() == mfs.size())
            mrfs = (mu = mrf.primaryKey).fields;

        if (mu == null)
            if (throwIfMetaLookupFails())
                throw primaryKeyNotExists(key.$referencesTable());
            else
                return;

        mt.foreignKeys.add(new MutableForeignKey(
            (UnqualifiedName) key.getUnqualifiedName(), mt, mfs, mu, mrfs, key.$deleteRule(), key.$updateRule(),
            key.$enforced(), key.$deferrable(), key.$initiallyDeferred()
        ));
    }

    private final void drop(List<MutableTable> tables, MutableTable table, Cascade cascade) {
        for (boolean check : cascade == CASCADE ? new boolean [] { false } : new boolean [] { true, false }) {
            if (table.primaryKey != null)
                cascade(table.primaryKey, null, check ? RESTRICT : CASCADE);

            cascade(table.uniqueKeys, null, check);





















        }

        drop(tables, table);
    }

    private final <N extends MutableNamed> void drop(List<N> list, N item) {
        Iterator<N> it = list.iterator();

        while (it.hasNext()) {
            if (it.next().nameEquals(item.name())) {
                it.remove();
                break;
            }
        }
    }

    private final void dropColumns(MutableTable table, List<MutableField> fields, Cascade cascade) {
        Iterator<MutableIndex> it1 = table.indexes.iterator();

        for (boolean check : cascade == CASCADE ? new boolean [] { false } : new boolean [] { true, false }) {
            if (table.primaryKey != null) {
                if (anyMatch(table.primaryKey.fields, t1 -> fields.contains(t1))) {
                    cascade(table.primaryKey, fields, check ? RESTRICT : CASCADE);

                    if (!check)
                        table.primaryKey = null;
                }
            }

            cascade(table.uniqueKeys, fields, check);
        }

        cascade(table.foreignKeys, fields, false);

        indexLoop:
        while (it1.hasNext()) {
            MutableIndex index = it1.next();

            for (MutableSortField msf : index.fields) {
                if (fields.contains(msf.field)) {
                    it1.remove();
                    continue indexLoop;
                }
            }

            // [#20702] Dropping an included column drops the index, as in PostgreSQL
            if (anyMatch(index.include, mf -> fields.contains(mf)))
                it1.remove();
        }

        // Actual removal
        table.fields.removeAll(fields);
    }

    private final void cascade(List<? extends MutableKey> keys, List<MutableField> fields, boolean check) {
        Iterator<? extends MutableKey> it2 = keys.iterator();

        while (it2.hasNext()) {
            MutableKey key = it2.next();

            if (fields == null || anyMatch(key.fields, t1 -> fields.contains(t1))) {
                if (key instanceof MutableUniqueKey k)
                    cascade(k, fields, check ? RESTRICT : CASCADE);

                if (!check)
                    it2.remove();
            }
        }
    }

    private final void cascade(MutableUniqueKey key, List<MutableField> fields, Cascade cascade) {
        for (MutableTable mt : tables()) {
            Iterator<MutableForeignKey> it = mt.foreignKeys.iterator();

            while (it.hasNext()) {
                MutableForeignKey mfk = it.next();

                if (mfk.referencedKey.equals(key)) {
                    if (cascade == CASCADE)
                        it.remove();
                    else if (fields == null)
                        throw exception("Cannot drop constraint " + key + " because other objects depend on it");
                    else if (fields.size() == 1)
                        throw exception("Cannot drop column " + fields.get(0) + " because other objects depend on it");
                    else
                        throw exception("Cannot drop columns " + fields + " because other objects depend on them");
                }
            }
        }
    }

    /**
     * [#21104] Changing a column's data type doesn't affect its
     * <code>DEFAULT</code> expression, unless a dialect is known to behave
     * differently.
     */
    private final DataType<?> retainDefault(DataType<?> oldType, DataType<?> newType) {
        return oldType.defaulted()
            && !newType.defaulted()
            && !newType.identity()
            && !newType.computed()
            && !NO_SUPPORT_RETAIN_DEFAULT.contains(defaultIfNull(configuration.settings().getInterpreterDialect(), configuration.dialect()))
             ? newType.default_((Field) oldType.default_())
             : newType;
    }

    private final void accept0(AlterTableImpl query) {
        Table<?> table = query.$table();
        MutableSchema schema = getSchema(table.getSchema());
        MutableTable existing = schema.table(table, true);
        if (existing == null) {
            if (!query.$ifExists() && throwIfMetaLookupFails())
                throw notExists(table);

            return;
        }
        else if (!existing.options.type().isTable())
            throw objectNotTable(table);

        if (query.$add() != null) {
            for (TableElement fc : query.$add()) {
                if (fc instanceof Field && find(existing.fields, (Field<?>) fc) != null) {
                    if (throwIfMetaLookupFails())
                        throw alreadyExists(fc);
                    else
                        return;
                }
                else if (fc instanceof Constraint && !fc.getUnqualifiedName().empty() && existing.constraint((Constraint) fc) != null) {
                    if (throwIfMetaLookupFails())
                        throw alreadyExists(fc);
                    else
                        return;
                }
            }

            // TODO: ReverseIterable is not a viable approach if we also allow constraints to be added this way
            if (query.$addFirst()) {
                for (Field<?> f : assertFields(query, reverseIterable(query.$add())))
                    addField(existing, 0, (UnqualifiedName) f.getUnqualifiedName(), f.getDataType(), f.getCommentPart());
            }
            else if (query.$addBefore() != null) {
                int index = indexOrFail(existing.fields, query.$addBefore());

                for (Field<?> f : assertFields(query, reverseIterable(query.$add())))
                    addField(existing, index, (UnqualifiedName) f.getUnqualifiedName(), f.getDataType(), f.getCommentPart());
            }
            else if (query.$addAfter() != null) {
                int index = indexOrFail(existing.fields, query.$addAfter()) + 1;

                for (Field<?> f : assertFields(query, reverseIterable(query.$add())))
                    addField(existing, index, (UnqualifiedName) f.getUnqualifiedName(), f.getDataType(), f.getCommentPart());
            }
            else {
                for (TableElement fc : query.$add())
                    if (fc instanceof Field<?> f)
                        addField(existing, Integer.MAX_VALUE, (UnqualifiedName) fc.getUnqualifiedName(), f.getDataType(), f.getCommentPart());
                    else if (fc instanceof Constraint c)
                        addConstraint(query, c, existing);
                    else
                        throw unsupportedQuery(query);
            }
        }
        else if (query.$addColumn() != null) {
            if (find(existing.fields, query.$addColumn()) != null)
                if (!query.$ifNotExistsColumn() && throwIfMetaLookupFails())
                    throw alreadyExists(query.$addColumn());
                else
                    return;

            UnqualifiedName name = (UnqualifiedName) query.$addColumn().getUnqualifiedName();
            DataType<?> dataType = query.$addColumnType();
            Comment comment = query.$addColumn().getCommentPart();

            if (query.$addFirst())
                addField(existing, 0, name, dataType, comment);
            else if (query.$addBefore() != null)
                addField(existing, indexOrFail(existing.fields, query.$addBefore()), name, dataType, comment);
            else if (query.$addAfter() != null)
                addField(existing, indexOrFail(existing.fields, query.$addAfter()) + 1, name, dataType, comment);
            else
                addField(existing, Integer.MAX_VALUE, name, dataType, comment);
        }
        else if (query.$addConstraint() != null) {
            addConstraint(query, query.$addConstraint(), existing);
        }
        else if (query.$alterColumn() != null) {
            MutableField existingField = find(existing.fields, query.$alterColumn());

            if (existingField == null)
                if (!query.$ifExistsColumn() && throwIfMetaLookupFails())
                    throw notExists(query.$alterColumn());
                else
                    return;

            if (query.$alterColumnNullability() != null)
                existingField.type = existingField.type.nullability(query.$alterColumnNullability());
            // [#20730] ALTER COLUMN .. TYPE and MODIFY may change the referenced domain, UDT, or enum type
            else if (query.$alterColumnType() != null)
                existingField.changeType(retainDefault(existingField.type, query.$alterColumnType().nullability(
                      query.$alterColumnType().nullability() == Nullability.DEFAULT
                    ? existingField.type.nullability()
                    : query.$alterColumnType().nullability()

                // [#20793] Changing a column's type doesn't change its visibility
                ).hidden(existingField.type.hidden() || query.$alterColumnType().hidden())));
            else if (query.$alterColumnDefault() != null)
                existingField.type = existingField.type.default_((Field) query.$alterColumnDefault());
            else if (query.$alterColumnDropDefault())
                existingField.type = existingField.type.default_((Field) null);
            else if (query.$alterColumnSetIdentity() != null)
                if (query.$alterColumnSetIdentity() == GenerationMode.ALWAYS)
                    existingField.type = existingField.type.generatedAlwaysAsIdentity();
                else
                    existingField.type = existingField.type.generatedByDefaultAsIdentity();
            else if (query.$alterColumnDropIdentity())
                existingField.type = existingField.type.identityMode(null);
            else if (query.$alterColumnSetGenerated() != null)
                existingField.type = existingField.type.generatedAlwaysAs((Field) query.$alterColumnSetGenerated());
            else if (query.$alterColumnDropGenerated())
                existingField.type = existingField.type.generatedAlwaysAs((Generator) null);
            else if (query.$alterColumnHidden() != null)
                existingField.type = existingField.type.hidden(query.$alterColumnHidden());
            else
                throw unsupportedQuery(query);
        }
        else if (query.$changeColumnFrom() != null) {
            MutableField existingField = find(existing.fields, query.$changeColumnFrom());

            if (existingField == null)
                if (!query.$ifExistsColumn() && throwIfMetaLookupFails())
                    throw notExists(query.$changeColumnFrom());
                else
                    return;

            if (!query.$changeColumnFrom().getUnqualifiedName().equals(query.$changeColumnTo().getUnqualifiedName())) {
                if (find(existing.fields, query.$changeColumnTo()) != null)
                    if (throwIfMetaLookupFails())
                        throw alreadyExists(query.$changeColumnTo());
                    else
                        return;

                existingField.name((UnqualifiedName) query.$changeColumnTo().getUnqualifiedName());
            }

            // [#20730] CHANGE may change the referenced domain, UDT, or enum type
            existingField.changeType(query.$changeColumnType().nullability(
                  query.$changeColumnType().nullability() == Nullability.DEFAULT
                ? existingField.type.nullability()
                : query.$changeColumnType().nullability()
            ));
        }
        else if (query.$comment() != null) {
            existing.comment(query.$comment());
        }
        else if (query.$renameTo() != null && checkNotExists(schema, query.$renameTo())) {
            existing.name((UnqualifiedName) query.$renameTo().getUnqualifiedName());
        }
        else if (query.$renameColumn() != null) {
            MutableField mf = find(existing.fields, query.$renameColumn());

            if (mf == null) {
                if (throwIfMetaLookupFails())
                    throw notExists(query.$renameColumn());
                else
                    return;
            }
            else if (find(existing.fields, query.$renameColumnTo()) != null) {
                if (throwIfMetaLookupFails())
                    throw alreadyExists(query.$renameColumnTo());
                else
                    return;
            }
            else
                mf.name((UnqualifiedName) query.$renameColumnTo().getUnqualifiedName());
        }
        else if (query.$renameConstraint() != null) {
            MutableConstraint mc = existing.constraint(query.$renameConstraint(), true);

            if (existing.constraint(query.$renameConstraintTo()) != null) {
                if (throwIfMetaLookupFails())
                    throw alreadyExists(query.$renameConstraintTo());
                else
                    return;
            }
            else
                mc.name((UnqualifiedName) query.$renameConstraintTo().getUnqualifiedName());
        }
        else if (query.$renameIndex() != null) {
            MutableIndex index = index(table, query.$renameIndex(), false, true);

            if (index == null)
                return;
            else if (index(table, query.$renameIndexTo(), false, false) == null)
                index.name((UnqualifiedName) query.$renameIndexTo().getUnqualifiedName());
            else if (throwIfMetaLookupFails())
                throw alreadyExists(query.$renameIndexTo());
        }
        else if (query.$alterConstraint() != null) {
            MutableConstraint c = existing.constraint(query.$alterConstraint(), true);

            if (query.$alterConstraintEnforced() != null)
                c.enforced = query.$alterConstraintEnforced();

            if (query.$alterConstraintDeferrable() != null) {
                if (query.$alterConstraintDeferrable()) {
                    c.deferrable = query.$alterConstraintDeferrable();
                    c.initiallyDeferred = TRUE.equals(query.$alterConstraintInitiallyDeferred());
                }
                else {
                    c.deferrable = query.$alterConstraintDeferrable();
                    c.initiallyDeferred = false;
                }
            }
        }
        else if (query.$dropColumns() != null) {
            List<MutableField> fields = existing.fields(query.$dropColumns(), false);

            if (fields.size() < query.$dropColumns().size() && !query.$ifExistsColumn())
                existing.fields(query.$dropColumns(), true);

            dropColumns(existing, fields, query.$dropCascade());
        }
        else if (query.$dropConstraint() != null) dropConstraint: {
            Constraint constraint = query.$dropConstraint();

            if (constraint.getUnqualifiedName().empty()) {
                if (constraint instanceof QOM.ForeignKey f) {
                    Iterator<MutableForeignKey> fks = existing.foreignKeys.iterator();

                    while (fks.hasNext()) {
                        if (unnamedForeignKeyMatches(fks.next(), f)) {
                            fks.remove();
                            break dropConstraint;
                        }
                    }
                }

                // [#20737] Unnamed CHECK constraints are dropped by their condition
                else if (constraint instanceof QOM.Check c) {
                    Iterator<MutableCheck> chks = existing.checks.iterator();

                    while (chks.hasNext()) {
                        MutableCheck check = chks.next();

                        if (check.condition.equals(c.$condition())) {
                            chks.remove();
                            break dropConstraint;
                        }
                    }
                }
                else if (constraint instanceof QOM.UniqueKey u) {
                    Iterator<MutableUniqueKey> uks = existing.uniqueKeys.iterator();

                    while (uks.hasNext()) {
                        MutableUniqueKey key = uks.next();

                        if (key.fieldsEquals(u.$fields())) {
                            cascade(key, null, query.$dropCascade());
                            uks.remove();
                            break dropConstraint;
                        }
                    }
                }
            }

            else {
                Iterator<MutableForeignKey> fks = existing.foreignKeys.iterator();
                while (fks.hasNext()) {
                    if (fks.next().nameEquals((UnqualifiedName) constraint.getUnqualifiedName())) {
                        fks.remove();
                        break dropConstraint;
                    }
                }

                if (query.$dropConstraintType() != FOREIGN_KEY) {
                    Iterator<MutableUniqueKey> uks = existing.uniqueKeys.iterator();

                    while (uks.hasNext()) {
                        MutableUniqueKey key = uks.next();

                        if (key.nameEquals((UnqualifiedName) constraint.getUnqualifiedName())) {
                            cascade(key, null, query.$dropCascade());
                            uks.remove();
                            break dropConstraint;
                        }
                    }

                    Iterator<MutableCheck> chks = existing.checks.iterator();

                    while (chks.hasNext()) {
                        MutableCheck check = chks.next();

                        if (check.nameEquals((UnqualifiedName) constraint.getUnqualifiedName())) {
                            chks.remove();
                            break dropConstraint;
                        }
                    }

                    if (existing.primaryKey != null) {
                        if (existing.primaryKey.nameEquals((UnqualifiedName) constraint.getUnqualifiedName())) {
                            cascade(existing.primaryKey, null, query.$dropCascade());
                            existing.primaryKey = null;
                            break dropConstraint;
                        }
                    }
                }
            }

            Iterator<DelayedForeignKey> it = delayedForeignKeyDeclarations.iterator();
            while (it.hasNext()) {
                DelayedForeignKey key = it.next();

                if (existing.equals(key.table) && key.constraint.getUnqualifiedName().equals(constraint.getUnqualifiedName())) {
                    it.remove();
                    break dropConstraint;
                }
            }

            if (!query.$ifExistsConstraint() && throwIfMetaLookupFails())
                throw notExists(query.$dropConstraint());
        }
        else if (query.$dropConstraintType() == PRIMARY_KEY) {
            if (existing.primaryKey != null) {
                cascade(existing.primaryKey, null, query.$dropCascade());
                existing.primaryKey = null;
            }
            else if (throwIfMetaLookupFails())
                throw primaryKeyNotExists(table);
        }
        else
            throw unsupportedQuery(query);
    }

    /**
     * [#20698] An unnamed foreign key matches a key by its fields, its
     * referenced table, and its referenced fields. If no referenced fields are
     * specified, the key must reference the primary key, as in SQL.
     */
    private final boolean unnamedForeignKeyMatches(MutableForeignKey key, QOM.ForeignKey f) {
        if (!key.fieldsEquals(f.$fields()))
            return false;

        MutableSchema schema = getSchema(f.$referencesTable().getSchema());
        MutableTable referencedTable = schema == null ? null : schema.table(f.$referencesTable(), true);

        if (referencedTable == null || referencedTable != key.referencedKey.table)
            return false;

        List<? extends Field<?>> referencesFields = f.$referencesFields();
        if (referencesFields.isEmpty())
            return key.referencedKey == referencedTable.primaryKey;
        else if (referencesFields.size() != key.referencedFields.size())
            return false;

        for (int i = 0; i < referencesFields.size(); i++)
            if (!key.referencedFields.get(i).nameEquals((UnqualifiedName) referencesFields.get(i).getUnqualifiedName()))
                return false;

        return true;
    }

    private final Iterable<Field<?>> assertFields(Query query, Iterable<TableElement> fields) {
        return () -> new Iterator<Field<?>>() {
            final Iterator<TableElement> it = fields.iterator();

            @Override
            public boolean hasNext() {
                return it.hasNext();
            }

            @Override
            public Field<?> next() {
                TableElement next = it.next();

                if (next instanceof Field<?> f)
                    return f;
                else
                    throw unsupportedQuery(query);
            }

            @Override
            public void remove() {
                it.remove();
            }
        };
    }

    private final void addField(MutableTable existing, int index, UnqualifiedName name, DataType<?> dataType) {
        addField(existing, index, name, dataType, null);
    }

    private final void addField(MutableTable existing, int index, UnqualifiedName name, DataType<?> dataType, Comment comment) {
        MutableField field = new MutableField(name, existing, dataType);

        // [#20795] Keep column comments of CREATE TABLE and ALTER TABLE .. ADD
        if (comment != null && !comment.getComment().isEmpty())
            field.comment(comment);

        for (MutableField mf : existing.fields)
            if (mf.nameEquals(field.name())) {
                if (throwIfMetaLookupFails())
                    throw columnAlreadyExists(field.qualifiedName());
                else
                    return;
            }
            else if (mf.type.identity() && dataType.identity()) {
                if (throwIfMetaLookupFails())
                    throw exception("Table can only have one identity: " + mf.qualifiedName());
                else
                    return;
            }

        if (index == Integer.MAX_VALUE)
            existing.fields.add(field);
        else
            existing.fields.add(index, field);
    }

    private final void addField(MutableUDT existing, int index, UnqualifiedName name, DataType<?> dataType) {
        MutableUDTField field = new MutableUDTField(name, existing, dataType);

        for (MutableUDTField mf : existing.attributes)
            if (mf.nameEquals(field.name())) {
                if (throwIfMetaLookupFails())
                    throw attributeAlreadyExists(field.qualifiedName());
                else
                    return;
            }

        if (index == Integer.MAX_VALUE)
            existing.attributes.add(field);
        else
            existing.attributes.add(index, field);
    }

    private final void addConstraint(Query query, Constraint constraint, MutableTable existing) {
        if (!constraint.getUnqualifiedName().empty() && existing.constraint(constraint) != null)
            if (throwIfMetaLookupFails())
                throw alreadyExists(constraint);
            else
                return;

        if (constraint instanceof QOM.PrimaryKey p) {
            if (existing.primaryKey != null) {
                if (throwIfMetaLookupFails())
                    throw alreadyExists(constraint);
                else
                    return;
            }
            else
                existing.primaryKey = new MutableUniqueKey(
                    (UnqualifiedName) constraint.getUnqualifiedName(), existing, existing.fields(p.$fields(), true),
                    p.$enforced(), p.$deferrable(), p.$initiallyDeferred()
                );
        }
        else if (constraint instanceof QOM.UniqueKey u)
            existing.uniqueKeys.add(new MutableUniqueKey(
                (UnqualifiedName) constraint.getUnqualifiedName(), existing, existing.fields(u.$fields(), true),
                u.$enforced(), u.$deferrable(), u.$initiallyDeferred()
            ));
        else if (constraint instanceof QOM.ForeignKey f)
            addForeignKey(existing, f);
        else if (constraint instanceof QOM.Check c)
            existing.checks.add(new MutableCheck(
                (UnqualifiedName) constraint.getUnqualifiedName(), existing, c.$condition(),
                c.$enforced(), c.$deferrable(), c.$initiallyDeferred()
            ));
        else
            throw unsupportedQuery(query);
    }

    private final void accept0(DropTableImpl query) {
        Table<?> table = query.$table();

        MutableSchema schema = getSchema(table.getSchema());
        MutableTable existing = schema.table(table, true);
        if (existing == null) {
            if (!query.$ifExists() && throwIfMetaLookupFails())
                throw notExists(table);

            return;
        }
        else if (!existing.options.type().isTable())
            throw objectNotTable(table);
        else if (query.$temporary()
                && existing.options.type() != TableType.TEMPORARY
                && existing.options.type() != TableType.GLOBAL_TEMPORARY
                && existing.options.type() != TableType.LOCAL_TEMPORARY)
            throw objectNotTemporaryTable(table);

        drop(schema.tables, existing, query.$cascade());
    }

    private final void accept0(TruncateImpl<?> query) {
        for (Table<?> table : query.$table()) {
            MutableSchema schema = getSchema(table.getSchema());
            MutableTable existing = schema.table(table, true);

            if (existing == null) {
                if (throwIfMetaLookupFails())
                    throw notExists(table);
                else
                    return;
            }
            else if (!existing.options.type().isTable())
                throw objectNotTable(table);
            else if (query.$cascade() != Cascade.CASCADE && existing.hasReferencingKeys())
                throw exception("Cannot truncate table referenced by other tables. Use CASCADE: " + table);
        }
    }

    private final void accept0(CreateViewImpl<?> query) {
        Table<?> table = query.$view();
        MutableSchema schema = getSchema(table.getSchema(), true);

        MutableTable existing = schema.table(table, false);
        if (existing != null) {
            if (existing.options.type() != VIEW && !query.$materialized())
                throw objectNotView(table);
            else if (existing.options.type() != MATERIALIZED_VIEW && query.$materialized())
                throw objectNotMaterializedView(table);
            else if (query.$orReplace())
                drop(schema.tables, existing, RESTRICT);
            else if (!query.$ifNotExists() && throwIfMetaLookupFails())
                throw viewAlreadyExists(table);
            else
                return;
        }

        if (query.$query() instanceof Select<?> s) {





            newTable(table, schema, query.$fields(), s, null,
                query.$materialized() ? TableOptions.materializedView(s) : TableOptions.view(s)
            );
        }
        else
            newTable(table, schema, query.$fields(), null, null,
                query.$materialized() ? TableOptions.view() : TableOptions.materializedView()
            );
    }

    private final Function<Table<?>, Table<?>> resolve() {
        return t -> {
            MutableTable result = table(t, true);
            return result != null ? result.interpretedTable() : t;
        };
    }































    private final void accept0(AlterViewImpl query) {
        Table<?> table = query.$view();
        MutableSchema schema = getSchema(table.getSchema());

        MutableTable existing = schema.table(table, true);
        if (existing == null) {
            if (!query.$ifExists() && throwIfMetaLookupFails())
                if (query.$materialized())
                    throw materializedViewNotExists(table);
                else
                    throw viewNotExists(table);

            return;
        }
        else if (existing.options.type() != VIEW && !query.$materialized())
            throw objectNotView(table);
        else if (existing.options.type() != MATERIALIZED_VIEW && query.$materialized())
            throw objectNotMaterializedView(table);

        if (query.$renameTo() != null && checkNotExists(schema, query.$renameTo())) {
            existing.name((UnqualifiedName) query.$renameTo().getUnqualifiedName());
        }
        else if (query.$as() != null) {





            initTable(existing, query.$fields(), query.$as(), TableOptions.view(query.$as()));
        }
        else if (query.$comment() != null) {
            existing.comment(query.$comment());
        }
        else
            throw unsupportedQuery(query);
    }

    private final void accept0(DropViewImpl query) {
        Table<?> table = query.$view();
        MutableSchema schema = getSchema(table.getSchema());

        MutableTable existing = schema.table(table, true);
        if (existing == null) {
            if (!query.$ifExists() && throwIfMetaLookupFails())
                if (query.$materialized())
                    throw materializedViewNotExists(table);
                else
                    throw viewNotExists(table);

            return;
        }
        else if (existing.options.type() != VIEW && !query.$materialized())
            throw objectNotView(table);
        else if (existing.options.type() != MATERIALIZED_VIEW && query.$materialized())
            throw objectNotMaterializedView(table);

        drop(schema.tables, existing, query.$cascade());
    }

    private final void accept0(CreateSequenceImpl query) {
        Sequence<?> sequence = query.$sequence();
        MutableSchema schema = getSchema(sequence.getSchema(), true);

        MutableSequence existing = schema.sequence(sequence);
        if (existing != null) {
            if (!query.$ifNotExists() && throwIfMetaLookupFails())
                throw alreadyExists(sequence);

            return;
        }

        MutableSequence ms = new MutableSequence((UnqualifiedName) sequence.getUnqualifiedName(), schema);

        ms.dataType = query.$dataType();
        ms.startWith = query.$startWith();
        ms.incrementBy = query.$incrementBy();
        ms.minvalue = query.$noMinvalue() ? null : query.$minvalue();
        ms.maxvalue = query.$noMaxvalue() ? null : query.$maxvalue();
        ms.cycle = query.$cycle() == CycleOption.CYCLE;
        ms.cache = query.$noCache() ? null : query.$cache();
    }

    private final void accept0(AlterSequenceImpl<?> query) {
        Sequence<?> sequence = query.$sequence();
        MutableSchema schema = getSchema(sequence.getSchema());

        MutableSequence existing = schema.sequence(sequence);
        if (existing == null) {
            if (!query.$ifExists() && throwIfMetaLookupFails())
                throw notExists(sequence);

            return;
        }

        if (query.$renameTo() != null) {
            Sequence<?> renameTo = query.$renameTo();

            if (schema.sequence(renameTo) != null)
                if (throwIfMetaLookupFails())
                    throw alreadyExists(renameTo);
                else
                    return;

            existing.name((UnqualifiedName) renameTo.getUnqualifiedName());
        }
        else {
            boolean seen = false;

            if (query.$startWith() != null && (seen |= true))
                existing.startWith = query.$startWith();

            if (query.$incrementBy() != null && (seen |= true))
                existing.incrementBy = query.$incrementBy();

            if (query.$minvalue() != null && (seen |= true))
                existing.minvalue = query.$minvalue();
            else if (query.$noMinvalue() && (seen |= true))
                existing.minvalue = null;

            if (query.$maxvalue() != null && (seen |= true))
                existing.maxvalue = query.$maxvalue();
            else if (query.$noMaxvalue() && (seen |= true))
                existing.maxvalue = null;

            CycleOption cycle = query.$cycle();
            if (cycle != null && (seen |= true))
                existing.cycle = cycle == CycleOption.CYCLE;

            if (query.$cache() != null && (seen |= true))
                existing.cache = query.$cache();
            else if (query.$noCache() && (seen |= true))
                existing.cache = null;

            if ((query.$restart() || query.$restartWith() != null) && (seen |= true))
                // ignored
                ;

            if (!seen)
                throw unsupportedQuery(query);
        }
    }

    private final void accept0(DropSequenceImpl query) {
        Sequence<?> sequence = query.$sequence();
        MutableSchema schema = getSchema(sequence.getSchema());

        MutableSequence existing = schema.sequence(sequence);
        if (existing == null) {
            if (!query.$ifExists() && throwIfMetaLookupFails())
                throw notExists(sequence);

            return;
        }

        // [#20703] Without explicit CASCADE or RESTRICT, referencing column defaults are left untouched,
        //          for backwards compatibility. Only top level sequence functions are recognised, e.g.
        //          DEFAULT nextval('s'), not nested ones, e.g. DEFAULT coalesce(nextval('s'), 0)
        if (query.$cascade() != null) {
            List<MutableField> referencingFields = new ArrayList<>();

            for (MutableTable mt : tables())
                for (MutableField mf : mt.fields)
                    if (referencesSequence(mf.type.defaultValue(), existing))
                        referencingFields.add(mf);

            if (!referencingFields.isEmpty()) {
                if (query.$cascade() == RESTRICT)
                    throw exception("Sequence " + sequence.getQualifiedName() + " is still being referenced by column defaults: " + referencingFields);

                for (MutableField mf : referencingFields)
                    mf.type = mf.type.defaultValue((Field) null);
            }
        }

        schema.sequences.remove(existing);
    }

    private final boolean referencesSequence(Field<?> field, MutableSequence sequence) {
        Sequence<?> s = SequenceImpl.sequence(field);

        if (s == null)
            return false;

        MutableSchema schema = getSchema(s.getSchema());
        return schema != null && schema.sequence(s) == sequence;
    }
































































































































    private final void accept0(CreateIndexImpl query) {
        Index index = query.$index();
        Table<?> table = query.$table();
        MutableSchema schema = getSchema(table.getSchema());
        MutableTable mt = schema.table(table, true);

        if (mt == null)
            if (throwIfMetaLookupFails())
                throw notExists(table);
            else
                return;

        MutableIndex existing = find(mt.indexes, index);

        if (existing != null) {
            if (!query.$ifNotExists() && throwIfMetaLookupFails())
                throw alreadyExists(index);

            return;
        }

        List<MutableSortField> mtf = mt.sortFields(query.$on());
        List<MutableField> mti = mt.fields(query.$include(), true);
        mt.indexes.add(new MutableIndex((UnqualifiedName) index.getUnqualifiedName(), mt, mtf, mti, query.$unique(), query.$where()));
    }

    private final void accept0(AlterIndexImpl query) {
        Index index = query.$index();
        Table<?> table = query.$on() != null ? query.$on() : index.getTable();
        MutableIndex existing = index(table, index, query.$ifExists(), true);

        if (existing != null) {
            if (query.$renameTo() != null) {
                if (index(table, query.$renameTo(), false, false) == null)
                    existing.name((UnqualifiedName) query.$renameTo().getUnqualifiedName());
                else if (throwIfMetaLookupFails())
                    throw alreadyExists(query.$renameTo());
                else
                    return;
            }
            else
                throw unsupportedQuery(query);
        }
    }

    private final void accept0(DropIndexImpl query) {
        Index index = query.$index();
        Table<?> table = query.$on() != null ? query.$on() : index.getTable();
        MutableIndex existing = index(table, index, query.$ifExists(), true);

        if (existing != null)
            existing.table.indexes.remove(existing);
    }

    private final void accept0(CreateTypeImpl query) {
        Type<?> type = query.$type();
        MutableSchema schema = getSchema(type.getSchema(), true);

        MutableType existing = schema.type(type);
        if (existing != null) {
            if (!query.$ifNotExists() && throwIfMetaLookupFails())
                throw alreadyExists(type);

            return;
        }

        // [#20695] An empty enum type can't be distinguished from an empty UDT
        if (!query.$values().isEmpty()) {
            new MutableEnum((UnqualifiedName) type.getUnqualifiedName(), schema, map(query.$values(), v -> enumLiteral(query, v)));
            return;
        }

        MutableUDT mt = new MutableUDT((UnqualifiedName) type.getUnqualifiedName(), schema);

        for (Field<?> attribute : query.$attributes())
            addField(mt,
                Integer.MAX_VALUE,
                (UnqualifiedName) attribute.getUnqualifiedName(),
                attribute.getDataType()
            );
    }

    private static final String enumLiteral(Query query, Field<String> value) {
        if (value instanceof Param<?> p && p.getValue() != null)
            return String.valueOf(p.getValue());
        else
            throw unsupportedQuery(query);
    }

    private final void accept0(AlterTypeImpl query) {
        Type<?> type = query.$type();
        MutableSchema schema = getSchema(type.getSchema());
        MutableType existing = udtOrEnum(schema, type);
        if (existing == null) {
            if (!query.$ifExists() && throwIfMetaLookupFails())
                throw notExists(type);

            return;
        }

        if (query.$renameTo() != null) {
            if (checkNotExists(schema, query.$renameTo()))
                existing.name((UnqualifiedName) query.$renameTo().getUnqualifiedName());
        }

        // [#20700] ALTER TYPE .. SET SCHEMA
        else if (query.$setSchema() != null) {
            MutableSchema target = getSchema(query.$setSchema());

            if (target == null || target == schema)
                return;
            else if (!checkNotExists(target, type))
                return;

            if (existing instanceof MutableUDT u) {
                ((MutableNamedList<MutableUDT>) schema.udts).removeWithoutDrop(u);
                target.udts.add(u);
            }
            else if (existing instanceof MutableEnum e) {
                ((MutableNamedList<MutableEnum>) schema.enums).removeWithoutDrop(e);
                target.enums.add(e);
            }

            existing.schema = target;
        }

        // [#20700] ALTER TYPE .. ADD VALUE
        else if (query.$addValue() != null) {
            MutableEnum e = enumType(query, existing);
            String value = enumLiteral(query, query.$addValue());

            if (e.literals.contains(value)) {
                if (throwIfMetaLookupFails())
                    throw exception("Enum literal already exists in type " + type.getQualifiedName() + ": " + value);
                else
                    return;
            }

            e.literals.add(value);
        }

        // [#20700] ALTER TYPE .. RENAME VALUE
        else if (query.$renameValue() != null) {
            MutableEnum e = enumType(query, existing);
            String from = enumLiteral(query, query.$renameValue());
            String to = enumLiteral(query, query.$renameValueTo());
            int i = e.literals.indexOf(from);

            if (i < 0) {
                if (throwIfMetaLookupFails())
                    throw exception("Enum literal does not exist in type " + type.getQualifiedName() + ": " + from);
                else
                    return;
            }
            else if (e.literals.contains(to)) {
                if (throwIfMetaLookupFails())
                    throw exception("Enum literal already exists in type " + type.getQualifiedName() + ": " + to);
                else
                    return;
            }

            e.literals.set(i, to);
        }
        else
            throw unsupportedQuery(query);
    }

    private final MutableEnum enumType(Query query, MutableType type) {
        if (type instanceof MutableEnum e)
            return e;
        else
            throw exception("Type is not an enum type: " + type.qualifiedName());
    }

    private final void accept0(DropTypeImpl query) {
        for (Type<?> type : query.$types()) {
            MutableSchema schema = getSchema(type.getSchema());
            MutableType existing = udtOrEnum(schema, type);

            if (existing == null) {
                if (!query.$ifExists() && throwIfMetaLookupFails())
                    throw notExists(type);
            }
            else if (query.$cascade() != CASCADE) {
                if (!existing.referencedByFields.isEmpty())
                    throw exception("Type " + type.getQualifiedName() + " is still being referenced by fields: " + existing.referencedByFields);
                else if (!existing.referencedByAttributes.isEmpty())
                    throw exception("Type " + type.getQualifiedName() + " is still being referenced by attributes: " + existing.referencedByAttributes);
                else if (!existing.referencedByDomains.isEmpty())
                    throw exception("Type " + type.getQualifiedName() + " is still being referenced by domains: " + existing.referencedByDomains);
            }
        }

        for (Type<?> type : query.$types()) {
            MutableSchema schema = getSchema(type.getSchema());
            MutableType existing = udtOrEnum(schema, type);

            if (existing instanceof MutableUDT u)
                drop(schema.udts, u);
            else if (existing instanceof MutableEnum e)
                drop(schema.enums, e);
        }
    }

    private static final MutableType udtOrEnum(MutableSchema schema, Type<?> type) {
        MutableType result = schema.udt(type);
        return result != null ? result : schema.enumType(type);
    }

    private final void accept0(CreateDomainImpl<?> query) {
        Domain<?> domain = query.$domain();
        MutableSchema schema = getSchema(domain.getSchema(), true);

        MutableType existing = schema.type(domain);
        if (existing != null) {
            if (!query.$ifNotExists() && throwIfMetaLookupFails())
                throw alreadyExists(domain);

            return;
        }

        // [#10239] NOT NULL constraints are modelled by the DataType's nullability
        MutableDomain md = new MutableDomain((UnqualifiedName) domain.getUnqualifiedName(), schema, query.$dataType());

        if (query.$default_() != null)
            md.type = md.type.default_((Field) query.$default_());

        if (query.$constraints() != null)
            for (Constraint constraint : query.$constraints())
                if (constraint instanceof QOM.Check c)
                    md.checks.add(new MutableCheck(c));
    }

    private final void accept0(AlterDomainImpl<?> query) {
        Domain<?> domain = query.$domain();
        MutableSchema schema = getSchema(domain.getSchema());

        MutableDomain existing = schema.domain(domain);
        if (existing == null) {
            if (!query.$ifExists() && throwIfMetaLookupFails())
                throw notExists(domain);

            return;
        }

        if (query.$addConstraint() != null) {
            Constraint addConstraint = query.$addConstraint();

            if (find(existing.checks, addConstraint) != null)
                if (throwIfMetaLookupFails())
                    throw alreadyExists(addConstraint);
                else
                    return;

            existing.checks.add(new MutableCheck((QOM.Check) addConstraint));
        }
        else if (query.$dropConstraint() != null) {
            Constraint dropConstraint = query.$dropConstraint();
            MutableCheck mc = find(existing.checks, dropConstraint);

            if (mc == null) {
                if (!query.$dropConstraintIfExists() && throwIfMetaLookupFails())
                    throw notExists(dropConstraint);

                return;
            }

            existing.checks.remove(mc);
        }
        else if (query.$renameTo() != null) {
            Domain<?> renameTo = query.$renameTo();

            if (schema.domain(renameTo) != null)
                if (throwIfMetaLookupFails())
                    throw alreadyExists(renameTo);
                else
                    return;

            existing.name((UnqualifiedName) renameTo.getUnqualifiedName());
        }
        else if (query.$renameConstraint() != null) {
            Constraint renameConstraint = query.$renameConstraint();
            Constraint renameConstraintTo = query.$renameConstraintTo();

            MutableCheck mc = find(existing.checks, renameConstraint);

            if (mc == null) {
                if (!query.$renameConstraintIfExists() && throwIfMetaLookupFails())
                    throw notExists(renameConstraint);

                return;
            }
            else if (find(existing.checks, renameConstraintTo) != null) {
                if (throwIfMetaLookupFails())
                    throw alreadyExists(renameConstraintTo);
                else
                    return;
            }

            mc.name((UnqualifiedName) renameConstraintTo.getUnqualifiedName());
        }
        else if (query.$setDefault() != null) {
            existing.type = existing.type.defaultValue((Field) query.$setDefault());
        }
        else if (query.$dropDefault()) {
            existing.type = existing.type.defaultValue((Field) null);
        }
        else if (query.$setNotNull()) {
            existing.type = existing.type.notNull();
        }
        else if (query.$dropNotNull()) {
            existing.type = existing.type.null_();
        }

        // [#20782] ALTER DOMAIN .. SET DATA TYPE changes only the data type,
        //          not the domain's nullability or default. Referencing
        //          columns, attributes, and domains reference the domain by
        //          name, so they keep their references.
        else if (query.$setDataType() != null) {
            DataType<?> newType = query.$setDataType()
                .nullability(existing.type.nullability())
                .defaultValue((Field) existing.type.defaultValue());

            MutableSchema typeSchema = referencedTypeSchema(schema, newType);
            for (MutableDomain d = typeSchema == null ? null : typeSchema.domain(newType); d != null; d = d.referencedDomain)
                if (d == existing)
                    throw exception("Domain " + domain.getQualifiedName() + " cannot reference itself");

            existing.changeType(newType);
        }
        else
            throw unsupportedQuery(query);
    }

    private final void accept0(DropDomainImpl query) {
        Domain<?> domain = query.$domain();
        MutableSchema schema = getSchema(domain.getSchema());

        MutableDomain existing = schema.domain(domain);
        if (existing == null) {
            if (!query.$ifExists() && throwIfMetaLookupFails())
                throw notExists(domain);

            return;
        }

        if (query.$cascade() != Cascade.CASCADE) {
            if (!existing.referencedByFields.isEmpty())
                throw exception("Domain " + domain.getQualifiedName() + " is still being referenced by fields: " + existing.referencedByFields);
            else if (!existing.referencedByAttributes.isEmpty())
                throw exception("Domain " + domain.getQualifiedName() + " is still being referenced by attributes: " + existing.referencedByAttributes);
            else if (!existing.referencedByDomains.isEmpty())
                throw exception("Domain " + domain.getQualifiedName() + " is still being referenced by domains: " + existing.referencedByDomains);
        }

        for (MutableField mf : new ArrayList<>(existing.referencedByFields))
            dropColumns(mf.table, existing.referencedByFields, CASCADE);
        for (MutableUDTField mf : new ArrayList<>(existing.referencedByAttributes))
            drop(mf.udt.attributes, mf);

        schema.domains.remove(existing);
    }

    private final void accept0(CommentOnImpl query) {
        if (query.$table() != null) {
            MutableTable existing = table(query.$table());

            if (query.$isView() && existing.options.type() != VIEW)
                throw objectNotView(query.$table());
            else if (query.$isMaterializedView() && existing.options.type() != MATERIALIZED_VIEW)
                throw objectNotMaterializedView(query.$table());
            else
                table(query.$table()).comment(query.$comment());
        }
        else if (query.$field() != null)
            field(query.$field()).comment(query.$comment());
        else
            throw unsupportedQuery(query);
    }

    private final void accept0(SetSchema query) {
        currentSchema = getSchema(query.$schema());
    }

    private final void accept0(SetCommand query) {
        if ("foreign_key_checks".equals(query.$name().last().toLowerCase(locale))) {
            delayForeignKeyDeclarations = !Convert.convert(query.$value().getValue(), boolean.class);

            if (!delayForeignKeyDeclarations)
                applyDelayedForeignKeys();
        }
        else
            throw unsupportedQuery(query);
    }

    // -------------------------------------------------------------------------
    // Exceptions
    // -------------------------------------------------------------------------

    private static final DataDefinitionException unsupportedQuery(Query query) {
        return new DataDefinitionException("Unsupported query: " + query.getSQL());
    }

    private final DataDefinitionException exception(String message) {
        return new DataDefinitionException(message + ". Query: " + currentQuery);
    }

    private final DataDefinitionException schemaNotEmpty(Schema schema) {
        return exception("Schema is not empty: " + schema.getQualifiedName());
    }

    private final DataDefinitionException objectNotTable(Table<?> table) {
        return exception("Object is not a table: " + table.getQualifiedName());
    }

    private final DataDefinitionException objectNotTemporaryTable(Table<?> table) {
        return exception("Object is not a temporary table: " + table.getQualifiedName());
    }

    private final DataDefinitionException objectNotView(Table<?> table) {
        return exception("Object is not a view: " + table.getQualifiedName());
    }

    private final DataDefinitionException objectNotMaterializedView(Table<?> table) {
        return exception("Object is not a materialized view: " + table.getQualifiedName());
    }

    private final DataDefinitionException viewNotExists(Table<?> view) {
        return exception("View does not exist: " + view.getQualifiedName());
    }

    private final DataDefinitionException materializedViewNotExists(Table<?> view) {
        return exception("Materialized view does not exist: " + view.getQualifiedName());
    }

    private final DataDefinitionException viewAlreadyExists(Table<?> view) {
        return exception("View already exists: " + view.getQualifiedName());
    }

    private final DataDefinitionException materializedViewAlreadyExists(Table<?> view) {
        return exception("Materialized view already exists: " + view.getQualifiedName());
    }

    private final DataDefinitionException columnAlreadyExists(Name name) {
        return exception("Column already exists: " + name);
    }

    private final DataDefinitionException attributeAlreadyExists(Name name) {
        return exception("Attribute already exists: " + name);
    }

    private final DataDefinitionException notExists(Named named) {
        return notExists(typeName(named), named);
    }

    private final DataDefinitionException alreadyExists(Named named) {
        return alreadyExists(typeName(named), named);
    }

    private final boolean throwIfMetaLookupFails() {
        return configuration.settings().getInterpreterWithMetaLookups() == THROW_ON_FAILURE;
    }

    private static final String typeName(Named named) {

        // TODO: Move this to the Named interface
        if (named instanceof Catalog)
            return "Catalog";
        else if (named instanceof Schema)
            return "Schema";
        else if (named instanceof Table)
            return "Table";
        else if (named instanceof Field)
            return "Field";
        else if (named instanceof Sequence)
            return "Sequence";
        else if (named instanceof Domain)
            return "Domain or type";
        else if (named instanceof Type)
            return "Type";
        else if (named instanceof UDT)
            return "UDT or type";




        else
            return named.getClass().getSimpleName();
    }

    private final DataDefinitionException notExists(String type, Named named) {
        return exception(type + " does not exist: " + named.getQualifiedName());
    }

    private final DataDefinitionException alreadyExists(String type, Named named) {
        return exception(type + " already exists: " + named.getQualifiedName());
    }

    private final DataDefinitionException primaryKeyNotExists(Named named) {
        return exception("Primary key does not exist on table: " + named);
    }

    // -------------------------------------------------------------------------
    // Auxiliary methods
    // -------------------------------------------------------------------------

    private final Iterable<MutableTable> tables() {
        // TODO: Make this lazy
        List<MutableTable> result = new ArrayList<>();

        for (MutableCatalog catalog : catalogs)
            for (MutableSchema schema : catalog.schemas)
                result.addAll(schema.tables);

        return result;
    }

    private final MutableCatalog getCatalog(Catalog input, boolean create, boolean throwIfNotExists) {

        // [#10214] A catalog with a null or empty name (e.g. from an
        //          InformationSchema without TABLE_CATALOG) is the default
        //          catalog. AbstractName.equals() treats null and "" alike,
        //          but find() compares names via nameEquals0(), which doesn't.
        if (defaultIfNull(input.getName(), "").isEmpty())
            return defaultCatalog;

        MutableCatalog catalog;

        if ((catalog = find(catalogs, input)) == null) {
            if (create)
                catalogs.add(catalog = new MutableCatalog((UnqualifiedName) input.getUnqualifiedName()));
            else if (throwIfNotExists && throwIfMetaLookupFails())
                throw notExists(input);
        }

        return catalog;
    }

    private final MutableSchema getSchema(Schema input) {
        return getSchema(input, false);
    }

    private final MutableSchema getSchema(Schema input, boolean create) {
        return getSchema(input, create, true);
    }

    private final MutableSchema getSchema(Schema input, boolean create, boolean throwIfNotExists) {
        if (input == null)
            return currentSchema(create);

        MutableCatalog catalog = defaultCatalog;
        if (input.getCatalog() != null)
            catalog = getCatalog(input.getCatalog(), create, false);

        if (catalog == null)
            return null;

        MutableSchema schema;
        if ((schema = find(catalog.schemas, input)) == null) {

            // TODO createSchemaIfNotExists should probably be configurable
            if (create)
                schema = new MutableSchema((UnqualifiedName) input.getUnqualifiedName(), catalog, true);
            else if (throwIfNotExists && throwIfMetaLookupFails())
                throw notExists(input);
        }

        return schema;
    }

    private final MutableSchema currentSchema(boolean create) {
        if (currentSchema == null)
            currentSchema = getInterpreterSearchPathSchemas(create).get(0);

        return currentSchema;
    }

    private final List<MutableSchema> getInterpreterSearchPathSchemas(boolean create) {
        List<InterpreterSearchSchema> searchPath = configuration.settings().getInterpreterSearchPath();

        if (searchPath.isEmpty())
            return asList(defaultSchema);

        List<MutableSchema> result = new ArrayList<>();
        for (InterpreterSearchSchema schema : searchPath) {
            MutableSchema s = getSchema(schema(name(schema.getCatalog(), schema.getSchema())), false, false);

            if (s != null)
                result.add(s);
        }

        if (result.isEmpty())
            if (create)
                return asList(getSchema(schema(name(searchPath.get(0).getCatalog(), searchPath.get(0).getSchema())), true, false));
            else
                return asList(defaultSchema);

        return result;
    }

    private final MutableTable newTable(
        Table<?> table,
        MutableSchema schema,
        List<? extends Field<?>> columns,
        Select<?> select,
        Comment comment,
        TableOptions options
    ) {
        return initTable(
            new MutableTable((UnqualifiedName) table.getUnqualifiedName(), schema, comment, options),
            columns,
            select,
            options
        );
    }

    private final MutableTable initTable(
        MutableTable t,
        List<? extends Field<?>> columns,
        Select<?> select,
        TableOptions options
    ) {
        t.fields.clear();
        t.options = options;

        // TODO: [#13003] Merge the column and select types if both are available
        if (!columns.isEmpty())
            for (int i = 0; i < columns.size(); i++)
                addField(t, Integer.MAX_VALUE, (UnqualifiedName) columns.get(i).getUnqualifiedName(), columns.get(i).getDataType(), columns.get(i).getCommentPart());
        else if (select != null)
            for (Field<?> column : internalFieldsRow0((FieldsTrait) select).fields())
                addField(t, Integer.MAX_VALUE, (UnqualifiedName) column.getUnqualifiedName(), column.getDataType());
















        return t;
    }

    private final MutableTable table(Table<?> table) {
        return table(table, true);
    }

    private final MutableTable table(Table<?> table, boolean throwIfNotExists) {
        MutableTable result = null;

        if (table.getSchema() != null) {
            result = getSchema(table.getSchema(), false, throwIfNotExists).table(table, true);
        }
        else {
            for (MutableSchema s : getInterpreterSearchPathSchemas(false)) {
                result = s.table(table, true);

                if (result != null)
                    break;
            }
        }

        if (result == null && throwIfNotExists && throwIfMetaLookupFails())
            throw notExists(table);

        return result;
    }

    private final MutableIndex index(Table<?> table, Index index, boolean ifExists, boolean throwIfNotExists) {
        return tableElement(table, index, mt -> mt.indexes, ifExists, throwIfNotExists);
    }

    private final <N extends MutableNamed> N tableElement(
        Table<?> table,
        Named element,
        Function<? super MutableTable, ? extends List<N>> mutableElements,
        boolean ifExists,
        boolean throwIfNotExists
    ) {
        MutableSchema ms;
        MutableTable mt = null;
        N mn = null;

        if (table != null) {
            ms = getSchema(table.getSchema());
            mt = ms.table(table, true);
        }
        else {
            for (MutableTable mt1 : tables()) {
                if ((mn = find(mutableElements.apply(mt1), element)) != null) {
                    mt = mt1;
                    ms = mt1.schema;
                    break;
                }
            }
        }

        if (mt != null)
            mn = find(mutableElements.apply(mt), element);
        else if (table != null && throwIfNotExists && throwIfMetaLookupFails())
            throw notExists(table);

        if (mn == null && !ifExists && throwIfNotExists && throwIfMetaLookupFails())
            throw notExists(element);

        return mn;
    }










    private final boolean checkNotExists(MutableSchema schema, Table<?> table) {
        MutableTable mt = schema.table(table, true);

        if (mt != null)
            if (throwIfMetaLookupFails())
                throw alreadyExists(table, mt);
            else
                return false;

        return true;
    }

    private final boolean checkNotExists(MutableSchema schema, Type<?> type) {

        // [#20700] All types share the same namespace
        MutableType mu = schema.type(type);

        if (mu != null)
            if (throwIfMetaLookupFails())
                throw alreadyExists(type);
            else
                return false;

        return true;
    }

    private final DataDefinitionException alreadyExists(Table<?> t, MutableTable mt) {
        if (mt.options.type() == VIEW)
            return viewAlreadyExists(t);
        else if (mt.options.type() == MATERIALIZED_VIEW)
            return materializedViewAlreadyExists(t);
        else
            return alreadyExists(t);
    }

    private final MutableField field(Field<?> field) {
        return field(field, true);
    }

    private final MutableField field(Field<?> field, boolean throwIfNotExists) {
        MutableTable table = table(DSL.table(field.getQualifiedName().qualifier()), throwIfNotExists);

        if (table == null)
            if (throwIfNotExists && throwIfMetaLookupFails())
                throw notExists(field);
            else
                return null;

        MutableField result = find(table.fields, field);

        if (result == null && throwIfNotExists && throwIfMetaLookupFails())
            throw notExists(field);

        return result;
    }

    private static final <M extends MutableNamed> M find(M m, UnqualifiedName name) {
        if (m == null)
            return null;

        if (m.nameEquals(name))
            return m;
        else
            return null;
    }

    private static final <M extends MutableNamed> M find(M m, Named named) {
        return find(m, (UnqualifiedName) named.getUnqualifiedName());
    }

    private static final <M extends MutableNamed> M find(List<? extends M> list, Named named) {
        UnqualifiedName n = (UnqualifiedName) named.getUnqualifiedName();

        // TODO Avoid O(N) lookups. Use Maps instead
        for (M m : list)
            if ((m = find(m, n)) != null)
                return m;

        return null;
    }

    private final int indexOrFail(List<? extends MutableNamed> list, Named named) {
        int result = -1;

        // TODO Avoid O(N) lookups. Use Maps instead
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).nameEquals((UnqualifiedName) named.getUnqualifiedName())) {
                result = i;
                break;
            }
        }

        if (result == -1)
            throw notExists(named);

        return result;
    }

    static final InterpreterNameLookupCaseSensitivity caseSensitivity(Configuration configuration) {
        InterpreterNameLookupCaseSensitivity result = defaultIfNull(configuration.settings().getInterpreterNameLookupCaseSensitivity(), InterpreterNameLookupCaseSensitivity.DEFAULT);

        if (result == InterpreterNameLookupCaseSensitivity.DEFAULT) {
            switch (defaultIfNull(configuration.settings().getInterpreterDialect(), configuration.family()).family()) {















                case DUCKDB:
                case MARIADB:
                case MYSQL:
                case SQLITE:
                case TRINO:
                    return InterpreterNameLookupCaseSensitivity.NEVER;

                case DEFAULT:
                default:
                    return InterpreterNameLookupCaseSensitivity.WHEN_QUOTED;
            }
        }

        return result;
    }

    // -------------------------------------------------------------------------
    // Data model
    // -------------------------------------------------------------------------

    private abstract class MutableNamed {
        private UnqualifiedName                      name;
        private String                               upper;
        private Comment                              comment;

        MutableNamed(UnqualifiedName name) {
            this(name, null);
        }

        MutableNamed(UnqualifiedName name, Comment comment) {
            this.comment = comment;

            name(name);
        }

        Name qualifiedName() {
            MutableNamed parent = parent();

            if (parent == null)
                return name;
            else
                return parent.qualifiedName().append(name);
        }

        UnqualifiedName name() {
            return name;
        }

        void name(UnqualifiedName n) {
            this.name = n;
            this.upper = name.last().toUpperCase(locale);
        }

        Comment comment() {
            return comment;
        }

        void comment(Comment c) {
            this.comment = c;
        }

        boolean nameEquals(UnqualifiedName other) {
            return nameEquals0(name, upper, other, configuration, caseSensitivity, locale);
        }

        abstract MutableNamed parent();
        abstract void onDrop();

        @Override
        public String toString() {
            return qualifiedName().toString();
        }
    }
    static final boolean nameEquals0(
        Name n1,
        String n1Upper,
        Name n2,
        Configuration configuration,
        InterpreterNameLookupCaseSensitivity caseSensitivity,
        Locale locale
    ) {
        if (n1 instanceof UnqualifiedName && n2 instanceof UnqualifiedName) {
            return nameEquals0(
                (UnqualifiedName) n1,
                n1Upper,
                (UnqualifiedName) n2,
                configuration,
                caseSensitivity,
                locale
            );
        }
        else if (n1.qualified() && n2.qualified()) {
            Name q1 = n1.qualifier();

            return
                nameEquals0(
                    q1,
                    q1.last().toUpperCase(locale),
                    n2.qualifier(),
                    configuration,
                    caseSensitivity,
                    locale
                ) &&
                nameEquals0(
                    (UnqualifiedName) n1.unqualifiedName(),
                    n1.last().toUpperCase(locale),
                    (UnqualifiedName) n2.unqualifiedName(),
                    configuration,
                    caseSensitivity,
                    locale
                );
        }
        else
            return false;
    }

    static final boolean nameEquals0(
        UnqualifiedName n1,
        String n1Upper,
        UnqualifiedName n2,
        Configuration configuration,
        InterpreterNameLookupCaseSensitivity caseSensitivity,
        Locale locale
    ) {
        switch (caseSensitivity) {
            case ALWAYS:
                return n1.last().equals(n2.last());

            case WHEN_QUOTED:
                InterpreterQuotedNames q = configuration.settings().getInterpreterQuotedNames();
                return normaliseNameCase(configuration, n1.last(), UnqualifiedName.quoted(configuration, n1.last(), q, n1.quoted()), locale).equals(
                       normaliseNameCase(configuration, n2.last(), UnqualifiedName.quoted(configuration, n2.last(), q, n2.quoted()), locale));

            case NEVER:
                return n1Upper.equalsIgnoreCase(n2.last().toUpperCase(locale));

            case DEFAULT:
            default:
                throw new IllegalStateException();
        }
    }

    private final class MutableCatalog extends MutableNamed {
        List<MutableSchema> schemas = new MutableNamedList<>();

        MutableCatalog(UnqualifiedName name) {
            super(name, null);
        }

        @Override
        final void onDrop() {
            schemas.clear();
        }

        @Override
        final MutableNamed parent() {
            return null;
        }

        final InterpretedCatalog interpretedCatalog() {
            return interpretedCatalogs.computeIfAbsent(qualifiedName(), n -> new InterpretedCatalog());
        }

        private final class InterpretedCatalog extends CatalogImpl {
            InterpretedCatalog() {
                super(MutableCatalog.this.name(), MutableCatalog.this.comment());
            }

            @Override
            public final List<Schema> getSchemas() {
                return map(schemas, s -> s.interpretedSchema());
            }
        }
    }

    private final class MutableSchema extends MutableNamed  {
        MutableCatalog        catalog;
        List<MutableTable>    tables    = new MutableNamedList<>();
        List<MutableUDT>      udts      = new MutableNamedList<>();
        List<MutableEnum>     enums     = new MutableNamedList<>();
        List<MutableDomain>   domains   = new MutableNamedList<>();
        List<MutableSequence> sequences = new MutableNamedList<>();





        MutableSchema(UnqualifiedName name, MutableCatalog catalog, boolean visible) {
            super(name);

            this.catalog = catalog;

            if (visible)
                this.catalog.schemas.add(this);
        }

        @Override
        final void onDrop() {

            // [#20733] Unqualified objects must no longer be created in the dropped schema
            if (currentSchema == this)
                currentSchema = null;

            for (MutableTable table : tables) {
                for (MutableForeignKey referencingKey : table.referencingKeys())
                    referencingKey.table.foreignKeys.remove(referencingKey);




            }

            // [#20734] Dropping types cascades to referencing objects, including in other schemas
            tables.clear();
            domains.clear();
            udts.clear();
            enums.clear();
            sequences.clear();



        }

        @Override
        final MutableNamed parent() {
            return catalog;
        }

        final List<MutableType> allTypes() {
            return new AbstractList<MutableType>() {
                @Override
                public int size() {
                    return domains.size() + udts.size() + enums.size();
                }

                @Override
                public MutableType get(int index) {
                    int index0 = index;

                    if (index < domains.size())
                        return domains.get(index);
                    index -= domains.size();

                    if (index < udts.size())
                        return udts.get(index);
                    index -= udts.size();

                    if (index < enums.size())
                        return enums.get(index);

                    throw new IndexOutOfBoundsException("" + index0);
                }
            };
        }

        final InterpretedSchema interpretedSchema() {
            return interpretedSchemas.computeIfAbsent(qualifiedName(), n -> new InterpretedSchema(catalog.interpretedCatalog()));
        }

        final boolean isEmpty() {

            // [#20734] Domains and types prevent DROP SCHEMA .. RESTRICT, too
            return tables.isEmpty()
                && domains.isEmpty()
                && udts.isEmpty()
                && enums.isEmpty();
        }

        final MutableTable table(Named t, boolean forLookup) {
            MutableTable mt = find(tables, t);















            return mt;
        }

        final MutableType type(Named t) {
            return find(allTypes(), t);
        }

        final MutableUDT udt(Named t) {
            return find(udts, t);
        }

        final MutableEnum enumType(Named t) {
            return find(enums, t);
        }

        final MutableDomain domain(Named d) {
            return find(domains, d);
        }

        final MutableSequence sequence(Named s) {
            return find(sequences, s);
        }










        private final class InterpretedSchema extends SchemaImpl {
            InterpretedSchema(MutableCatalog.InterpretedCatalog catalog) {
                super(MutableSchema.this.name(), catalog, MutableSchema.this.comment());
            }

            @Override
            public final List<Table<?>> getTables() {
                return map(tables, t -> t.interpretedTable());
            }

            @Override
            public final List<UDT<?>> getUDTs() {
                return map(udts, u -> u.interpretedUDT());
            }

            @Override
            public final List<DataType<? extends EnumType>> getEnums() {
                return map(enums, e -> e.interpretedEnum());
            }

            @Override
            public final List<Domain<?>> getDomains() {
                return map(domains, d -> d.interpretedDomain());
            }

            @Override
            public final List<Sequence<?>> getSequences() {
                return map(sequences, s -> s.interpretedSequence());
            }









        }
    }

    private static final boolean isView(TableOptions options) {
        return options.type() == MATERIALIZED_VIEW
            || options.type() == VIEW;
    }

    private abstract class MutableQualified extends MutableNamed {
        MutableSchema schema;

        MutableQualified(UnqualifiedName name, MutableSchema schema, Comment comment) {
            super(name, comment);

            this.schema = schema;
        }

        @Override
        final MutableNamed parent() {
            return schema;
        }
    }

    private final class MutableTable extends MutableQualified {
        TableOptions            options;
        List<MutableField>      fields              = new MutableNamedList<>();
        MutableUniqueKey        primaryKey;
        List<MutableUniqueKey>  uniqueKeys          = new MutableNamedList<>();
        List<MutableForeignKey> foreignKeys         = new MutableNamedList<>();
        List<MutableCheck>      checks              = new MutableNamedList<>();
        List<MutableIndex>      indexes             = new MutableNamedList<>();







        MutableTable(UnqualifiedName name, MutableSchema schema, Comment comment, TableOptions options) {
            super(name, schema, comment);

            this.options = options;
            schema.tables.add(this);
        }

        @Override
        final void onDrop() {
            if (primaryKey != null)
                primaryKey.onDrop();

            uniqueKeys.clear();
            foreignKeys.clear();
            checks.clear();
            indexes.clear();
            fields.clear();




        }












        final InterpretedTable interpretedTable() {
            return interpretedTables.computeIfAbsent(qualifiedName(), n -> new InterpretedTable(schema.interpretedSchema()));
        }

        boolean hasReferencingKeys() {
            if (primaryKey != null && !primaryKey.referencingKeys.isEmpty())
                return true;
            else
                return anyMatch(uniqueKeys, uk -> !uk.referencingKeys.isEmpty());
        }

        List<MutableForeignKey> referencingKeys() {
            List<MutableForeignKey> result = new ArrayList<>();

            if (primaryKey != null)
                result.addAll(primaryKey.referencingKeys);

            for (MutableUniqueKey uk : uniqueKeys)
                result.addAll(uk.referencingKeys);

            return result;
        }

        final MutableConstraint constraint(Constraint constraint, boolean failIfNotFound) {
            MutableConstraint result;

            if ((result = find(foreignKeys, constraint)) != null)
                return result;

            if ((result = find(uniqueKeys, constraint)) != null)
                return result;

            if ((result = find(checks, constraint)) != null)
                return result;

            if ((result = find(primaryKey, constraint)) != null)
                return result;

            if (failIfNotFound && throwIfMetaLookupFails())
                throw notExists(constraint);

            return null;
        }

        final MutableNamed constraint(Constraint constraint) {
            return constraint(constraint, false);
        }

        final List<MutableField> fields(Collection<? extends Field<?>> fs, boolean failIfNotFound) {
            List<MutableField> result = new ArrayList<>();

            for (Field<?> f : fs) {
                MutableField mf = find(fields, f);

                if (mf != null)
                    result.add(mf);
                else if (failIfNotFound && throwIfMetaLookupFails())
                    throw exception("Field does not exist in table: " + f.getQualifiedName());
            }

            return result;
        }

        final List<MutableSortField> sortFields(Collection<? extends OrderField<?>> ofs) {
            return map(ofs, (OrderField<?> of) -> {
                SortField<?> sf = Tools.sortField(of);
                MutableField mf = find(fields, sf.$field());

                if (mf == null && throwIfMetaLookupFails())
                    throw exception("Field does not exist in table: " + sf.$field().getQualifiedName());

                return new MutableSortField(mf, sf.$sortOrder());
            });
        }

        final MutableUniqueKey uniqueKey(List<MutableField> mrfs) {
            Set<MutableField> set = new HashSet<>(mrfs);

            if (primaryKey != null && set.equals(new HashSet<>(primaryKey.fields)))
                return primaryKey;
            else
                return Tools.findAny(uniqueKeys, mu -> set.equals(new HashSet<>(mu.fields)));
        }

        private final class InterpretedTable extends TableImpl<Record> {
            InterpretedTable(MutableSchema.InterpretedSchema schema) {
                super(MutableTable.this.name(), schema, null, (ForeignKey<?, Record>) null, null, null, null, MutableTable.this.comment(), MutableTable.this.options, null);

                for (MutableField field : MutableTable.this.fields)
                    createField(field.name(), field.interpretedType(), field.comment() != null ? field.comment().getComment() : null);
            }

            @Override
            public final UniqueKey<Record> getPrimaryKey() {
                return MutableTable.this.primaryKey != null
                     ? MutableTable.this.primaryKey.interpretedKey()
                     : null;
            }

            @Override
            public final List<UniqueKey<Record>> getUniqueKeys() {
                return map(MutableTable.this.uniqueKeys, uk -> uk.interpretedKey());
            }

            @Override
            public List<ForeignKey<Record, ?>> getReferences() {
                return map(MutableTable.this.foreignKeys, fk -> fk.interpretedKey());
            }

            @Override
            public List<Check<Record>> getChecks() {
                return map(MutableTable.this.checks, c -> new CheckImpl<>(this, c.name(), c.condition, c.enforced, c.deferrable, c.initiallyDeferred));
            }

            @Override
            public final List<Index> getIndexes() {
                return map(MutableTable.this.indexes, i -> i.interpretedIndex());
            }









        }
    }

    private abstract class MutableType extends MutableQualified {
        List<MutableField>    referencedByFields     = new MutableNamedList<>();
        List<MutableUDTField> referencedByAttributes = new MutableNamedList<>();
        List<MutableDomain>   referencedByDomains    = new MutableNamedList<>();

        MutableType(UnqualifiedName name, MutableSchema schema) {
            super(name, schema, null);
        }

        @Override
        /* non-final */ void onDrop() {
            referencedByDomains.clear();
            referencedByAttributes.clear();
            referencedByFields.clear();
        }
    }

    private final class MutableUDT extends MutableType {
        List<MutableUDTField> attributes = new MutableNamedList<>();

        MutableUDT(UnqualifiedName name, MutableSchema schema) {
            super(name, schema);

            schema.udts.add(this);
        }

        @Override
        final void onDrop() {
            schema.udts.remove(this);
            attributes.clear();

            super.onDrop();
        }

        final InterpretedUDT interpretedUDT() {
            return interpretedTypes.computeIfAbsent(qualifiedName(), n -> new InterpretedUDT(schema.interpretedSchema()));
        }

        private final class InterpretedUDT extends UDTImpl {
            InterpretedUDT(Schema schema) {
                super(MutableUDT.this.name(), schema, null, comment(), false);

                for (MutableUDTField field : MutableUDT.this.attributes)
                    createField(field.name(), field.interpretedType(), this, field.comment() != null ? field.comment().getComment() : null);
            }
        }

        /**
         * [#20735] The {@link DataType} of fields, attributes, and domains
         * referencing this UDT, reflecting the UDT's current name and schema.
         * <p>
         * If the UDT has neither been renamed nor moved to another schema since
         * the referencing type was declared, the referencing type is returned
         * as is.
         */
        final DataType<?> interpretedDataType(DataType<?> referencing, MutableSchema referencingSchema) {
            Name r = referencing.getQualifiedName();

            if (schema == referencedTypeSchema(referencingSchema, referencing) && nameEquals((UnqualifiedName) r.unqualifiedName()))
                return referencing;

            // [#20735] Qualify the type if it was qualified before, or if it now lives in another schema
            Name n = schema.name().empty() || (!r.qualified() && schema == referencingSchema)
                ? DSL.name(name().last())
                : DSL.name(schema.name().last(), name().last());

            DataType<?> result = new DefaultDataType<>(referencing.getDialect(), (Class) referencing.getType(), n)
                .nullability(referencing.nullability());

            if (referencing.defaulted())
                result = result.defaultValue((Field) referencing.defaultValue());

            return result;
        }
    }

    /**
     * [#20695] An enum type, e.g. created by <code>CREATE TYPE … AS ENUM</code>.
     */
    private final class MutableEnum extends MutableType {
        List<String> literals;

        MutableEnum(UnqualifiedName name, MutableSchema schema, List<String> literals) {
            super(name, schema);

            this.literals = new ArrayList<>(literals);
            schema.enums.add(this);
        }

        @Override
        final void onDrop() {
            schema.enums.remove(this);

            super.onDrop();
        }

        /**
         * [#9509] The enum type as exposed by {@link Schema#getEnums()},
         * reflecting its current name, schema, and literals.
         */
        final EnumLiteralsDataType interpretedEnum() {

            // [#10476] Fields referencing this enum type render it via EnumType.getName()
            //          and EnumType.getSchema(), which produce quoted names. The enum
            //          type is named the same way, e.g. when exporting DDL.
            Name n = schema.name().empty()
                ? DSL.name(name().last())
                : DSL.name(schema.name().last(), name().last());

            return new EnumLiteralsDataType(n, literals);
        }

        /**
         * The {@link DataType} of fields, attributes, and domains referencing
         * this enum type, applied to the referencing type's nullability and
         * default, and reflecting the enum type's current name, schema, and
         * literals.
         * <p>
         * Unlike {@link #interpretedEnum()}, this data type is backed by an
         * {@link EnumType} class, compiled in memory, such that values of
         * referencing fields can be bound and fetched.
         */
        final DataType<?> interpretedDataType(DataType<?> referencing) {
            int length = 1;
            for (String literal : literals)
                length = Math.max(length, literal.length());

            DataType<?> result = VARCHAR(length)
                .asEnumDataType(interpretedEnum().enumClass())
                .nullability(referencing.nullability());

            if (referencing.defaulted())
                result = result.defaultValue((Field) referencing.defaultValue());

            return result;
        }
    }

    private final class MutableDomain extends MutableType {
        DataType<?>        type;
        List<MutableCheck> checks = new MutableNamedList<>();
        MutableDomain      referencedDomain;
        MutableUDT         referencedUdt;
        MutableEnum        referencedEnum;

        MutableDomain(UnqualifiedName name, MutableSchema schema, DataType<?> type) {
            super(name, schema);

            this.type = type;
            schema.domains.add(this);

            resolveReferences();
            registerReferences();
        }

        private final void resolveReferences() {
            MutableSchema typeSchema = referencedTypeSchema(schema, type);
            this.referencedDomain = typeSchema == null ? null : typeSchema.domain(type);
            this.referencedUdt = typeSchema == null ? null : typeSchema.udt(type);
            this.referencedEnum = typeSchema == null ? null : typeSchema.enumType(type);
        }

        private final void registerReferences() {
            if (this.referencedDomain != null)
                this.referencedDomain.referencedByDomains.add(this);
            if (this.referencedUdt != null)
                this.referencedUdt.referencedByDomains.add(this);
            if (this.referencedEnum != null)
                this.referencedEnum.referencedByDomains.add(this);
        }

        private final void unregisterReferences() {
            if (this.referencedDomain != null)
                ((MutableNamedList<MutableDomain>) this.referencedDomain.referencedByDomains).removeWithoutDrop(this);
            if (this.referencedUdt != null)
                ((MutableNamedList<MutableDomain>) this.referencedUdt.referencedByDomains).removeWithoutDrop(this);
            if (this.referencedEnum != null)
                ((MutableNamedList<MutableDomain>) this.referencedEnum.referencedByDomains).removeWithoutDrop(this);
        }

        /**
         * [#20782] Change the type, updating the references to domains, UDTs,
         * and enum types.
         */
        final void changeType(DataType<?> newType) {
            unregisterReferences();
            this.type = newType;
            resolveReferences();
            registerReferences();
        }

        @Override
        final void onDrop() {
            schema.domains.remove(this);
            // TODO: Cascade to tables, etc.

            if (this.referencedDomain != null)
                this.referencedDomain.referencedByDomains.remove(this);
            if (this.referencedUdt != null)
                this.referencedUdt.referencedByDomains.remove(this);
            if (this.referencedEnum != null)
                this.referencedEnum.referencedByDomains.remove(this);

            super.onDrop();
        }

        final InterpretedDomain interpretedDomain() {
            return interpretedDomains.computeIfAbsent(qualifiedName(), n -> new InterpretedDomain(schema.interpretedSchema()));
        }

        final Check<?>[] interpretedChecks() {
            return map(checks, c -> new CheckImpl<>(null, c.name(), c.condition, c.enforced, c.deferrable, c.initiallyDeferred), Check[]::new);
        }

        private final class InterpretedDomain extends DomainImpl {
            InterpretedDomain(Schema schema) {
                super(schema, MutableDomain.this.name(), comment(),
                      referencedEnum != null
                    ? referencedEnum.interpretedDataType(type)
                    : referencedUdt != null
                    ? referencedUdt.interpretedDataType(type, MutableDomain.this.schema)
                    : type,
                    interpretedChecks()
                );
            }
        }
    }

    private final class MutableSequence<T extends Number> extends MutableQualified {

        DataType<T> dataType;
        Field<T>    startWith;
        Field<T>    incrementBy;
        Field<T>    minvalue;
        Field<T>    maxvalue;
        boolean     cycle;
        Field<T>    cache;

        MutableSequence(UnqualifiedName name, MutableSchema schema) {
            super(name, schema, null);

            schema.sequences.add(this);
        }

        @Override
        final void onDrop() {}

        final InterpretedSequence interpretedSequence() {
            return interpretedSequences.computeIfAbsent(qualifiedName(), n -> new InterpretedSequence(schema.interpretedSchema()));
        }

        private final class InterpretedSequence extends SequenceImpl<T> {
            InterpretedSequence(Schema schema) {
                super(
                    MutableSequence.this.name(),
                    schema,
                    MutableSequence.this.comment(),
                    MutableSequence.this.dataType != null
                        ? MutableSequence.this.dataType
                        : (DataType<T>) SQLDataType.BIGINT,
                    MutableSequence.this.startWith,
                    MutableSequence.this.incrementBy,
                    MutableSequence.this.minvalue,
                    MutableSequence.this.maxvalue,
                    MutableSequence.this.cycle,
                    MutableSequence.this.cache
                );
            }
        }
    }

































































































    private abstract class MutableConstraint extends MutableNamed {
        MutableTable table;
        boolean      enforced;
        boolean      deferrable;
        boolean      initiallyDeferred;

        MutableConstraint(
            UnqualifiedName name,
            MutableTable table,
            boolean enforced,
            boolean deferrable,
            boolean initiallyDeferred
        ) {
            super(name);

            this.table = table;
            this.enforced = enforced;
            this.deferrable = deferrable;
            this.initiallyDeferred = initiallyDeferred;
        }

        @Override
        final MutableNamed parent() {
            return table;
        }
    }

    private abstract class MutableKey extends MutableConstraint {
        List<MutableField> fields;

        MutableKey(
            UnqualifiedName name,
            MutableTable table,
            List<MutableField> fields,
            boolean enforced,
            boolean deferrable,
            boolean initiallyDeferred
        ) {
            super(name, table, enforced, deferrable, initiallyDeferred);

            this.fields = fields;
        }

        final boolean fieldsEquals(List<? extends Field<?>> f) {
            if (fields.size() != f.size())
                return false;
            else
                return allMatch(fields, (x, i) -> x.nameEquals((UnqualifiedName) f.get(i).getUnqualifiedName()));
        }
    }

    private final class MutableCheck extends MutableConstraint {
        Condition condition;

        MutableCheck(QOM.Check check) {
            this(
                (UnqualifiedName) check.getUnqualifiedName(),
                null,
                check.$condition(),
                check.$enforced(),
                check.$deferrable(),
                check.$initiallyDeferred()
            );
        }

        MutableCheck(
            UnqualifiedName name,
            MutableTable table,
            Condition condition,
            boolean enforced,
            boolean deferrable,
            boolean initiallyDeferred
        ) {
            super(name, table, enforced, deferrable, initiallyDeferred);

            this.condition = condition;
        }

        @Override
        final void onDrop() {}

        @Override
        final Name qualifiedName() {

            // TODO: Find a better way to identify unnamed constraints.
            if (name().empty())
                return super.qualifiedName().append(condition.toString());
            else
                return super.qualifiedName();
        }
    }

    private final class MutableUniqueKey extends MutableKey {
        List<MutableForeignKey> referencingKeys = new MutableNamedList<>();

        MutableUniqueKey(
            UnqualifiedName name,
            MutableTable table,
            List<MutableField> fields,
            boolean enforced,
            boolean deferrable,
            boolean initiallyDeferred
        ) {
            super(name, table, fields, enforced, deferrable, initiallyDeferred);
        }

        @Override
        final void onDrop() {
            // TODO Is this StackOverflowError safe?
            referencingKeys.clear();
        }

        @Override
        final Name qualifiedName() {

            // TODO: Find a better way to identify unnamed constraints.
            if (name().empty())
                return super.qualifiedName().append(fields.toString());
            else
                return super.qualifiedName();
        }

        final UniqueKeyImpl<Record> interpretedKey() {
            Name qualifiedName = qualifiedName();
            UniqueKeyImpl<Record> result = interpretedUniqueKeys.get(qualifiedName);

            if (result == null) {
                MutableTable.InterpretedTable t = table.interpretedTable();

                // Add to map before adding bi-directionality to avoid StackOverflowErrors
                interpretedUniqueKeys.put(qualifiedName, result = new UniqueKeyImpl<>(
                    t,
                    name(),
                    map(fields, f -> (TableField<Record, ?>) t.field(f.name()), TableField[]::new),
                    enforced,
                    deferrable,
                    initiallyDeferred
                ));

                for (MutableForeignKey referencingKey : referencingKeys)
                    result.references.add((ForeignKey) referencingKey.interpretedKey());
            }

            return result;
        }
    }

    private final class MutableForeignKey extends MutableKey {
        MutableUniqueKey   referencedKey;
        List<MutableField> referencedFields;

        ForeignKeyRule     onDelete;
        ForeignKeyRule     onUpdate;

        MutableForeignKey(
            UnqualifiedName name,
            MutableTable table,
            List<MutableField> fields,
            MutableUniqueKey referencedKey,
            List<MutableField> referencedFields,
            ForeignKeyRule onDelete,
            ForeignKeyRule onUpdate,
            boolean enforced,
            boolean deferrable,
            boolean initiallyDeferred
        ) {
            super(name, table, fields, enforced, deferrable, initiallyDeferred);

            this.referencedKey = referencedKey;
            this.referencedKey.referencingKeys.add(this);
            this.referencedFields = referencedFields;
            this.onDelete = onDelete;
            this.onUpdate = onUpdate;
        }

        @Override
        final void onDrop() {
            this.referencedKey.referencingKeys.remove(this);
        }

        @Override
        final Name qualifiedName() {

            // TODO: Find a better way to identify unnamed constraints.
            if (name().empty())
                return super.qualifiedName().append(referencedKey.qualifiedName());
            else
                return super.qualifiedName();
        }

        final ForeignKey<Record, ?> interpretedKey() {
            Name qualifiedName = qualifiedName();
            ReferenceImpl<Record, ?> result = interpretedForeignKeys.get(qualifiedName);

            if (result == null) {
                MutableTable.InterpretedTable t = table.interpretedTable();
                UniqueKeyImpl<Record> uk = referencedKey.interpretedKey();

                interpretedForeignKeys.put(qualifiedName, result = new ReferenceImpl<>(
                    t,
                    name(),
                    map(fields, f -> (TableField<Record, ?>) t.field(f.name()), TableField[]::new),
                    uk,
                    map(referencedFields, f -> (TableField<Record, ?>) uk.getTable().field(f.name()), TableField[]::new),
                    onDelete,
                    onUpdate,
                    enforced,
                    deferrable,
                    initiallyDeferred
                ));
            }

            return result;
        }

    }

    private final class MutableIndex extends MutableNamed {
        MutableTable           table;
        List<MutableSortField> fields;
        List<MutableField>     include;
        boolean                unique;
        Condition              where;

        MutableIndex(UnqualifiedName name, MutableTable table, List<MutableSortField> fields, boolean unique, Condition where) {
            this(name, table, fields, new ArrayList<>(), unique, where);
        }

        MutableIndex(UnqualifiedName name, MutableTable table, List<MutableSortField> fields, List<MutableField> include, boolean unique, Condition where) {
            super(name);

            this.table = table;
            this.fields = fields;
            this.include = include;
            this.unique = unique;
            this.where = where;
        }

        @Override
        final void onDrop() {}

        @Override
        final MutableNamed parent() {
            return table;
        }

        @Override
        final Name qualifiedName() {

            // TODO: Can we have unnamed indexes?
            return super.qualifiedName();
        }

        final Index interpretedIndex() {
            Name qualifiedName = qualifiedName();
            Index result = interpretedIndexes.get(qualifiedName);

            if (result == null) {
                Table<?> t = table.interpretedTable();
                interpretedIndexes.put(qualifiedName, result = new IndexImpl(
                    name(),
                    t,
                    map(fields, msf -> t.field(msf.name()).sort(msf.sort), SortField[]::new),
                    map(include, mf -> t.field(mf.name()), Field[]::new),
                    where,
                    unique
                ));
            }

            return result;
        }
    }

    /**
     * [#20734] The schema containing a referenced type: the type's own schema,
     * if the type is qualified, or the referencing object's schema otherwise.
     */
    private final MutableSchema referencedTypeSchema(MutableSchema referencing, DataType<?> type) {
        Name name = type.getQualifiedName();

        if (name.qualified())
            return getSchema(schema(name.qualifier()), false, false);
        else
            return referencing;
    }

    private abstract class MutableTyped extends MutableNamed {
        final MutableQualified qualifier;
        DataType<?>            type;
        MutableDomain          referencedDomain;
        MutableUDT             referencedUdt;
        MutableEnum            referencedEnum;

        MutableTyped(UnqualifiedName name, MutableQualified qualifier, DataType<?> type) {
            super(name);

            this.qualifier = qualifier;
            this.type = type;
            resolveReferences();
        }

        private final void resolveReferences() {
            MutableSchema typeSchema = referencedTypeSchema(qualifier.schema, type);
            this.referencedDomain = typeSchema == null ? null : typeSchema.domain(type);
            this.referencedUdt = typeSchema == null ? null : typeSchema.udt(type);
            this.referencedEnum = typeSchema == null ? null : typeSchema.enumType(type);
        }

        /**
         * [#20730] Change the type, updating the references to domains, UDTs,
         * and enum types.
         */
        final void changeType(DataType<?> newType) {
            unregisterReferences();
            this.type = newType;
            resolveReferences();
            registerReferences();
        }

        /**
         * Add this object to its referenced types' lists of referencing objects.
         */
        abstract void registerReferences();

        /**
         * Remove this object from its referenced types' lists of referencing
         * objects, without dropping it.
         */
        abstract void unregisterReferences();

        /**
         * [#20695] [#20735] The type as exposed by interpreted meta data,
         * resolving enum types and UDTs lazily, such that they reflect the
         * current enum type or UDT.
         */
        final DataType<?> interpretedType() {
            return referencedEnum != null
                 ? referencedEnum.interpretedDataType(type)
                 : referencedUdt != null
                 ? referencedUdt.interpretedDataType(type, referencingSchema())
                 : type;
        }

        /**
         * The schema of the object declaring this typed element.
         */
        abstract MutableSchema referencingSchema();
    }

    private final class MutableField extends MutableTyped {
        MutableTable table;

        MutableField(UnqualifiedName name, MutableTable table, DataType<?> type) {
            super(name, table, type);

            this.table = table;
            registerReferences();
        }

        @Override
        final void registerReferences() {
            if (this.referencedDomain != null)
                this.referencedDomain.referencedByFields.add(this);
            if (this.referencedUdt != null)
                this.referencedUdt.referencedByFields.add(this);
            if (this.referencedEnum != null)
                this.referencedEnum.referencedByFields.add(this);
        }

        @Override
        final void unregisterReferences() {
            if (this.referencedDomain != null)
                ((MutableNamedList<MutableField>) this.referencedDomain.referencedByFields).removeWithoutDrop(this);
            if (this.referencedUdt != null)
                ((MutableNamedList<MutableField>) this.referencedUdt.referencedByFields).removeWithoutDrop(this);
            if (this.referencedEnum != null)
                ((MutableNamedList<MutableField>) this.referencedEnum.referencedByFields).removeWithoutDrop(this);
        }

        @Override
        final void onDrop() {
            table.fields.remove(this);

            if (this.referencedDomain != null)
                this.referencedDomain.referencedByFields.remove(this);
            if (this.referencedUdt != null)
                this.referencedUdt.referencedByFields.remove(this);
            if (this.referencedEnum != null)
                this.referencedEnum.referencedByFields.remove(this);
        }

        @Override
        final MutableNamed parent() {
            return table;
        }

        @Override
        final MutableSchema referencingSchema() {
            return table.schema;
        }
    }

    private final class MutableUDTField extends MutableTyped {
        MutableUDT udt;

        MutableUDTField(UnqualifiedName name, MutableUDT udt, DataType<?> type) {
            super(name, udt, type);

            this.udt = udt;
            registerReferences();
        }

        @Override
        final void registerReferences() {
            if (this.referencedDomain != null)
                this.referencedDomain.referencedByAttributes.add(this);
            if (this.referencedUdt != null)
                this.referencedUdt.referencedByAttributes.add(this);
            if (this.referencedEnum != null)
                this.referencedEnum.referencedByAttributes.add(this);
        }

        @Override
        final void unregisterReferences() {
            if (this.referencedDomain != null)
                ((MutableNamedList<MutableUDTField>) this.referencedDomain.referencedByAttributes).removeWithoutDrop(this);
            if (this.referencedUdt != null)
                ((MutableNamedList<MutableUDTField>) this.referencedUdt.referencedByAttributes).removeWithoutDrop(this);
            if (this.referencedEnum != null)
                ((MutableNamedList<MutableUDTField>) this.referencedEnum.referencedByAttributes).removeWithoutDrop(this);
        }

        @Override
        final void onDrop() {
            udt.attributes.remove(this);

            if (this.referencedDomain != null)
                this.referencedDomain.referencedByAttributes.remove(this);
            if (this.referencedUdt != null)
                this.referencedUdt.referencedByAttributes.remove(this);
            if (this.referencedEnum != null)
                this.referencedEnum.referencedByAttributes.remove(this);
        }

        @Override
        final MutableNamed parent() {
            return udt;
        }

        @Override
        final MutableSchema referencingSchema() {
            return udt.schema;
        }
    }

    private final class MutableSortField extends MutableNamed {
        MutableField field;
        SortOrder    sort;

        MutableSortField(MutableField field, SortOrder sort) {
            super(field.name());

            this.field = field;
            this.sort = sort;
        }

        // [#20726] The sort field's name is always the referenced field's current name,
        //          such that renaming the field cascades to indexes
        @Override
        final UnqualifiedName name() {
            return field.name();
        }

        @Override
        final Name qualifiedName() {
            return field.qualifiedName();
        }

        @Override
        final boolean nameEquals(UnqualifiedName other) {
            return field.nameEquals(other);
        }

        @Override
        final void onDrop() {}

        @Override
        final MutableNamed parent() {
            return field.parent();
        }
    }

    private final class MutableNamedList<N extends MutableNamed> extends AbstractList<N> {
        private final List<N> delegate = new ArrayList<>();

        @Override
        public N get(int index) {
            return delegate.get(index);
        }

        @Override
        public int size() {
            return delegate.size();
        }

        @Override
        public N set(int index, N element) {
            return delegate.set(index, element);
        }

        @Override
        public void add(int index, N element) {
            delegate.add(index, element);
        }

        @Override
        public N remove(int index) {
            N removed = delegate.remove(index);
            removed.onDrop();
            return removed;
        }

        /**
         * Remove an element without dropping it, e.g. when moving it to
         * another list.
         */
        final boolean removeWithoutDrop(N element) {
            return delegate.remove(element);
        }
    }

    @Override
    public String toString() {
        return meta().toString();
    }
}
