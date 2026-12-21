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



import static java.util.Arrays.asList;

// ...
// ...
import static org.jooq.SQLDialect.DUCKDB;
import static org.jooq.SQLDialect.FIREBIRD;
import static org.jooq.SQLDialect.H2;
import static org.jooq.SQLDialect.MARIADB;
// ...
// ...
import static org.jooq.SQLDialect.POSTGRES;
// ...
// ...
// ...
// ...
import static org.jooq.SQLDialect.YUGABYTEDB;
import static org.jooq.impl.DSL.name;
import static org.jooq.impl.DSL.resultQuery;
import static org.jooq.impl.Keywords.K_FINAL;
import static org.jooq.impl.Keywords.K_NEW;
import static org.jooq.impl.Keywords.K_OLD;
import static org.jooq.impl.Keywords.K_RETURNING;
import static org.jooq.impl.Keywords.K_TABLE;
import static org.jooq.impl.Names.N_DELETED;
import static org.jooq.impl.Names.N_OLD;
import static org.jooq.impl.Tools.abstractDMLQuery;
import static org.jooq.impl.Tools.increment;
import static org.jooq.impl.Tools.map;
import static org.jooq.impl.Tools.SimpleDataKey.DATA_RENDERING_DATA_CHANGE_DELTA_TABLE;
import static org.jooq.impl.Tools.SimpleDataKey.DATA_TOP_LEVEL_CTE;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.jooq.Asterisk;
import org.jooq.Context;
import org.jooq.DMLQuery;
import org.jooq.Delete;
import org.jooq.Field;
import org.jooq.Insert;
import org.jooq.Name;
// ...
import org.jooq.QualifiedAsterisk;
import org.jooq.QueryPart;
import org.jooq.Record;
// ...
import org.jooq.SQLDialect;
import org.jooq.Select;
import org.jooq.SelectFieldOrAsterisk;
import org.jooq.Table;
import org.jooq.TableField;
import org.jooq.TableOptions;
// ...
import org.jooq.Update;
import org.jooq.impl.QOM.ResultOption;


/**
 * @author Lukas Eder
 */
final class DataChangeDeltaTable<R extends Record>
extends
    AbstractTable<R>
implements
    AutoAlias<Table<R>>,
    QOM.DataChangeDeltaTable<R>
{

    static final Set<SQLDialect> EMULATE_USING_CTE             = SQLDialect.supportedBy(POSTGRES, YUGABYTEDB);
    static final Set<SQLDialect> EMULATE_OLD_USING_RETURNING   = SQLDialect.supportedBy(DUCKDB, FIREBIRD, MARIADB);
    static final Set<SQLDialect> EMULATE_NEW_USING_RETURNING   = SQLDialect.supportedBy(DUCKDB);
    static final Set<SQLDialect> EMULATE_FINAL_USING_RETURNING = SQLDialect.supportedBy(DUCKDB, FIREBIRD, MARIADB);
    static final Set<SQLDialect> SUPPORT_RETURNING_OLD         = SQLDialect.supportedBy(FIREBIRD, POSTGRES);

    final ResultOption           resultOption;
    final DMLQuery<R>            query;
    final Table<R>               table;
    final Name                   alias;

    DataChangeDeltaTable(ResultOption resultOption, DMLQuery<R> query) {
        this(resultOption, query, table(query));
    }

    private DataChangeDeltaTable(ResultOption resultOption, DMLQuery<R> query, Table<R> table) {
        this(resultOption, query, table, table.getUnqualifiedName());
    }

    private DataChangeDeltaTable(ResultOption resultOption, DMLQuery<R> query, Table<R> table, Name alias) {
        super(TableOptions.expression(), alias);

        this.resultOption = resultOption;
        this.query = query;
        this.table = table;
        this.alias = alias;
    }

    @SuppressWarnings({ "rawtypes", "unchecked" })
    private static final <R extends Record> Table<R> table(DMLQuery<R> query) {
        if (query instanceof Insert || query instanceof Update || query instanceof Delete)
            return (Table<R>) abstractDMLQuery(query).table();
        else if (query instanceof MergeImpl m)
            return m.table();
        else
            throw new IllegalStateException("Unsupported query type: " + query);
    }

    // -------------------------------------------------------------------------
    // XXX: QueryPart API
    // -------------------------------------------------------------------------

    final boolean emulateUsingReturning(Context<?> ctx) {
        switch (resultOption) {
            case OLD:
                return EMULATE_OLD_USING_RETURNING.contains(ctx.dialect());
            case NEW:
                return EMULATE_NEW_USING_RETURNING.contains(ctx.dialect());
            case FINAL:
                return EMULATE_FINAL_USING_RETURNING.contains(ctx.dialect());
            default:
                throw new IllegalStateException("Unsupported result option: " + resultOption);
        }
    }

    @Override
    public final void accept(Context<?> ctx) {
        if (EMULATE_USING_CTE.contains(ctx.dialect()))
            acceptCte(ctx);
        else
            acceptNative(ctx);
    }

    private final void acceptCte(Context<?> ctx) {
        TopLevelCte cte = (TopLevelCte) ctx.data(DATA_TOP_LEVEL_CTE);

        if (cte != null)
            cte.add(name(alias).as(
                resultQuery("{0}",

                    // TODO: Immutable QueryParts would be really useful here, to add a RETURNING clause to a query without mutating it
                    CustomQueryPart.of(c2 -> {
                        c2.visit(query).formatSeparator()
                            .visit(K_RETURNING).sql(' ').visit(new SelectFieldList<>(returning(c2)));
                    })
                )
            ));

        ctx.visit(DSL.table(alias));
    }

    private final List<Field<?>> returning(Context<?> ctx) {
        if (returningOld(ctx))
            return map(table.fields(), f -> oldField(f));
        else
            return asList(table.fields());
    }

    /**
     * [#21098] UPDATE .. RETURNING and MERGE .. RETURNING produce the new
     * values of a row, unless the old values are requested explicitly.
     */
    final boolean returningOld(Context<?> ctx) {
        return resultOption == ResultOption.OLD
            && (query instanceof Update || query instanceof MergeImpl)
            && SUPPORT_RETURNING_OLD.contains(ctx.dialect());
    }

    /**
     * [#21098] A reference to the old value of a column in a
     * <code>RETURNING</code> clause.
     * <p>
     * [#15174] Starting from jOOQ 3.22, this is available as
     * <code>DSL.old(Field)</code>.
     */
    private static final <T> Field<T> oldField(Field<T> field) {
        return CustomField.of(N_OLD, field.getDataType(), c -> {
            switch (c.family()) {











                default:
                    c.visit(N_OLD.append(field.getUnqualifiedName()));
                    break;
            }
        });
    }





























    private final void acceptNative(Context<?> ctx) {
        switch (resultOption) {
            case FINAL: ctx.visit(K_FINAL); break;
            case OLD: ctx.visit(K_OLD); break;
            case NEW: ctx.visit(K_NEW); break;
            default: throw new IllegalStateException("Unsupported result option: " + resultOption);
        }

        ctx.sql(' ').visit(K_TABLE)
           .sqlIndentStart(" (");







        increment(ctx.data(), DATA_RENDERING_DATA_CHANGE_DELTA_TABLE, () -> ctx.visit(query).sqlIndentEnd(')'));
    }


















    // -------------------------------------------------------------------------
    // XXX: Table API
    // -------------------------------------------------------------------------

    @Override
    public Table<R> as(Name as) {
        return new TableAlias<>(new DataChangeDeltaTable<>(resultOption, query, table, as), as);
    }

    @Override
    public Table<R> as(Name as, Name... fieldAliases) {
        return new TableAlias<>(new DataChangeDeltaTable<>(resultOption, query, table, as), as, fieldAliases);
    }

    @Override
    public final Table<R> autoAlias(Context<?> ctx, Table<R> t) {
        return t.as(alias);
    }

    @Override
    public final Class<? extends R> getRecordType() {
        return table.getRecordType();
    }

    @SuppressWarnings("unchecked")
    @Override
    final FieldsImpl<R> fields0() {
        return ((AbstractRow<R>) table.as(alias).fieldsRow()).fields;
    }

    // -------------------------------------------------------------------------
    // XXX: Query Object Model
    // -------------------------------------------------------------------------

    @Override
    public final ResultOption $resultOption() {
        return resultOption;
    }

    @Override
    public final DMLQuery<R> $query() {
        return query;
    }














}
