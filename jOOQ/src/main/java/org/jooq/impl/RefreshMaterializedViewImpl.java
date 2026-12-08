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
import org.jooq.impl.QOM.WithOrWithoutData;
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
 * The <code>REFRESH MATERIALIZED VIEW</code> statement.
 */
@SuppressWarnings({ "rawtypes", "unused" })
final class RefreshMaterializedViewImpl
extends
    AbstractDDLQuery
implements
    QOM.RefreshMaterializedView,
    RefreshMaterializedViewStep
{

    final Table<?>          view;
    final boolean           concurrently;
          WithOrWithoutData withData;

    RefreshMaterializedViewImpl(
        Configuration configuration,
        Table<?> view,
        boolean concurrently
    ) {
        this(
            configuration,
            view,
            concurrently,
            null
        );
    }

    RefreshMaterializedViewImpl(
        Configuration configuration,
        Table<?> view,
        boolean concurrently,
        WithOrWithoutData withData
    ) {
        super(configuration);

        this.view = view;
        this.concurrently = concurrently;
        this.withData = withData;
    }

    // -------------------------------------------------------------------------
    // XXX: DSL API
    // -------------------------------------------------------------------------

    @Override
    public final RefreshMaterializedViewImpl withData() {
        this.withData = WithOrWithoutData.WITH_DATA;
        return this;
    }

    @Override
    public final RefreshMaterializedViewImpl withNoData() {
        this.withData = WithOrWithoutData.WITH_NO_DATA;
        return this;
    }

    // -------------------------------------------------------------------------
    // XXX: QueryPart API
    // -------------------------------------------------------------------------



    private static final Set<SQLDialect> SUPPORT_CONCURRENTLY = SQLDialect.supportedBy(POSTGRES, YUGABYTEDB);
    private static final Set<SQLDialect> SUPPORT_WITH_DATA    = SQLDialect.supportedBy(POSTGRES, YUGABYTEDB);




    @Override
    public final void accept(Context<?> ctx) {
        switch (ctx.family()) {

















            case CLICKHOUSE:
                ctx.visit(K_SYSTEM).sql(' ').visit(K_REFRESH).sql(' ').visit(K_VIEW).sql(' ').visit(view);
                acceptWithData(ctx);
                break;

            default:
                ctx.visit(K_REFRESH).sql(' ').visit(K_MATERIALIZED).sql(' ').visit(K_VIEW).sql(' ');

                if (concurrently && SUPPORT_CONCURRENTLY.contains(ctx.dialect()))
                    ctx.visit(K_CONCURRENTLY).sql(' ');

                ctx.visit(view);
                acceptWithData(ctx);
                break;
        }
    }

    private final void acceptWithData(Context<?> ctx) {

        // [#15533] WITH DATA is the default, so it can be omitted where it
        //          isn't supported. WITH NO DATA can't be emulated.
        if (withData == WithOrWithoutData.WITH_NO_DATA
            || withData == WithOrWithoutData.WITH_DATA && SUPPORT_WITH_DATA.contains(ctx.dialect()))
            ctx.sql(' ').visit(withData.keyword);
    }



    // -------------------------------------------------------------------------
    // XXX: Query Object Model
    // -------------------------------------------------------------------------

    @Override
    public final Table<?> $view() {
        return view;
    }

    @Override
    public final boolean $concurrently() {
        return concurrently;
    }

    @Override
    public final WithOrWithoutData $withData() {
        return withData;
    }

    @Override
    public final QOM.RefreshMaterializedView $view(Table<?> newValue) {
        return $constructor().apply(newValue, $concurrently(), $withData());
    }

    @Override
    public final QOM.RefreshMaterializedView $concurrently(boolean newValue) {
        return $constructor().apply($view(), newValue, $withData());
    }

    @Override
    public final QOM.RefreshMaterializedView $withData(WithOrWithoutData newValue) {
        return $constructor().apply($view(), $concurrently(), newValue);
    }

    public final Function3<? super Table<?>, ? super Boolean, ? super WithOrWithoutData, ? extends QOM.RefreshMaterializedView> $constructor() {
        return (a1, a2, a3) -> new RefreshMaterializedViewImpl(configuration(), a1, a2, a3);
    }























}

