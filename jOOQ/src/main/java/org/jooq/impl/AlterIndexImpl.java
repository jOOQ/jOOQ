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

import static org.jooq.impl.DSL.*;
import static org.jooq.impl.Internal.*;
import static org.jooq.impl.Keywords.*;
import static org.jooq.impl.Names.*;
import static org.jooq.impl.SQLDataType.*;
import static org.jooq.impl.Tools.*;
import static org.jooq.impl.Tools.BooleanDataKey.*;
import static org.jooq.impl.Tools.ExtendedDataKey.*;
import static org.jooq.impl.Tools.SimpleDataKey.*;
import static org.jooq.SQLDialect.*;

import org.jooq.*;
import org.jooq.Function1;
import org.jooq.Record;
import org.jooq.conf.ParamType;
import org.jooq.tools.StringUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;



/**
 * The <code>ALTER INDEX</code> statement.
 */
@SuppressWarnings({ "hiding", "rawtypes", "unused" })
final class AlterIndexImpl
extends
    AbstractDDLQuery
implements
    QOM.AlterIndex,
    AlterIndexOnStep,
    AlterIndexStep,
    AlterIndexFinalStep
{

    final Index    index;
    final boolean  ifExists;
          Table<?> on;
          Index    renameTo;

    AlterIndexImpl(
        Configuration configuration,
        Index index,
        boolean ifExists
    ) {
        this(
            configuration,
            index,
            ifExists,
            null,
            null
        );
    }

    AlterIndexImpl(
        Configuration configuration,
        Index index,
        boolean ifExists,
        Table<?> on,
        Index renameTo
    ) {
        super(configuration);

        this.index = index;
        this.ifExists = ifExists;
        this.on = on;
        this.renameTo = renameTo;
    }

    // -------------------------------------------------------------------------
    // XXX: DSL API
    // -------------------------------------------------------------------------

    @Override
    public final AlterIndexImpl on(String on) {
        return on(DSL.table(DSL.name(on)));
    }

    @Override
    public final AlterIndexImpl on(Name on) {
        return on(DSL.table(on));
    }

    @Override
    public final AlterIndexImpl on(Table<?> on) {
        this.on = on;
        return this;
    }

    @Override
    public final AlterIndexImpl renameTo(String renameTo) {
        return renameTo(DSL.index(DSL.name(renameTo)));
    }

    @Override
    public final AlterIndexImpl renameTo(Name renameTo) {
        return renameTo(DSL.index(renameTo));
    }

    @Override
    public final AlterIndexImpl renameTo(Index renameTo) {
        this.renameTo = renameTo;
        return this;
    }

    // -------------------------------------------------------------------------
    // XXX: QueryPart API
    // -------------------------------------------------------------------------



    private static final Clause[]            CLAUSES              = { Clause.ALTER_INDEX };
    private static final Set<SQLDialect>     NO_SUPPORT_IF_EXISTS = SQLDialect.supportedBy(CUBRID, DERBY, FIREBIRD, MARIADB, MYSQL);
    private static final Set<SQLDialect>     SUPPORT_RENAME_INDEX = SQLDialect.supportedBy(DERBY);
    private static final Set<SQLDialect>     NO_SUPPORT_QUALIFIED = SQLDialect.supportedBy(DERBY);

    private final boolean supportsIfExists(Context<?> ctx) {
        return !NO_SUPPORT_IF_EXISTS.contains(ctx.dialect());
    }

    @Override
    public final void accept(Context<?> ctx) {
        if (ifExists && !supportsIfExists(ctx))
            tryCatch(ctx, DDLStatementType.ALTER_INDEX, c -> accept0(c));
        else
            accept0(ctx);
    }

    private final void accept0(Context<?> ctx) {
        boolean renameIndex = SUPPORT_RENAME_INDEX.contains(ctx.dialect());

        switch (ctx.family()) {


            case MARIADB:
            case MYSQL: {
                ctx.visit(K_ALTER_TABLE).sql(' ')
                   .visit(on).sql(' ')
                   .visit(K_RENAME_INDEX).sql(' ')
                   .qualify(false, c -> c.visit(index)).sql(' ')
                   .visit(K_TO).sql(' ')
                   .qualify(false, c -> c.visit(renameTo));

                break;
            }






































            default: {
                ctx.start(Clause.ALTER_INDEX_INDEX)
                   .visit(renameIndex ? K_RENAME_INDEX : K_ALTER_INDEX);

                if (ifExists && supportsIfExists(ctx))
                    ctx.sql(' ').visit(K_IF_EXISTS);

                ctx.sql(' ');

                // [#9869] Qualify the index with the ON table's schema, not
                //         with the ON table itself
                // [#20926] Derby can only rename indexes in the current schema
                if (NO_SUPPORT_QUALIFIED.contains(ctx.dialect()))
                    ctx.qualify(false, c -> c.visit(index));
                else
                    ctx.visit(IndexImpl.qualifyIndex(index, on));

                ctx.end(Clause.ALTER_INDEX_INDEX).sql(' ');

                if (renameTo != null)
                    ctx.start(Clause.ALTER_INDEX_RENAME)
                       .visit(renameIndex ? K_TO : K_RENAME_TO).sql(' ')
                       .qualify(false, c -> c.visit(renameTo))
                       .end(Clause.ALTER_INDEX_RENAME);

                break;
            }
        }
    }

    @Override
    public final Clause[] clauses(Context<?> ctx) {
        return CLAUSES;
    }



    // -------------------------------------------------------------------------
    // XXX: Query Object Model
    // -------------------------------------------------------------------------

    @Override
    public final Index $index() {
        return index;
    }

    @Override
    public final boolean $ifExists() {
        return ifExists;
    }

    @Override
    public final Table<?> $on() {
        return on;
    }

    @Override
    public final Index $renameTo() {
        return renameTo;
    }

    @Override
    public final QOM.AlterIndex $index(Index newValue) {
        return $constructor().apply(newValue, $ifExists(), $on(), $renameTo());
    }

    @Override
    public final QOM.AlterIndex $ifExists(boolean newValue) {
        return $constructor().apply($index(), newValue, $on(), $renameTo());
    }

    @Override
    public final QOM.AlterIndex $on(Table<?> newValue) {
        return $constructor().apply($index(), $ifExists(), newValue, $renameTo());
    }

    @Override
    public final QOM.AlterIndex $renameTo(Index newValue) {
        return $constructor().apply($index(), $ifExists(), $on(), newValue);
    }

    public final Function4<? super Index, ? super Boolean, ? super Table<?>, ? super Index, ? extends QOM.AlterIndex> $constructor() {
        return (a1, a2, a3, a4) -> new AlterIndexImpl(configuration(), a1, a2, a3, a4);
    }


























}

