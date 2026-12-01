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
 * The <code>LAST DAY</code> statement.
 */
@SuppressWarnings({ "rawtypes", "unchecked", "unused" })
final class LastDay<T>
extends
    AbstractField<T>
implements
    QOM.LastDay<T>
{

    final Field<T> date;

    LastDay(
        Field<T> date
    ) {
        super(
            N_LAST_DAY,
            allNotNull((DataType) dataType(date), date)
        );

        this.date = nullSafeNotNull(date, (DataType) OTHER);
    }

    // -------------------------------------------------------------------------
    // XXX: QueryPart API
    // -------------------------------------------------------------------------

    @Override
    public final void accept(Context<?> ctx) {
        switch (ctx.family()) {






            case CLICKHOUSE:
                ctx.visit(retainTime(function(N_toLastDayOfMonth, getDataType(), date)));
                break;







            case FIREBIRD: {





                ctx.visit(N_LAST_DAY).sql('(').visit(K_OF).sql(' ').visit(K_MONTH).sql(' ').visit(K_FROM).sql(' ').visit(date).sql(')');
                break;
            }



            case POSTGRES:
            case YUGABYTEDB:
                ctx.visit(retainTime(DSL.cast(new DateAdd<>(new DateAdd<>(function(N_DATE_TRUNC, TIMESTAMP, inline("month"), date), one(), DatePart.MONTH), inline(-1), DatePart.DAY), getDataType())));
                break;












            case SQLITE:
                ctx.visit(retainTime(function(N_DATE, getDataType(), date, inline("start of month"), inline("+1 month"), inline("-1 day"))));
                break;

            case TRINO:
                ctx.visit(retainTime(function(N_LAST_DAY_OF_MONTH, getDataType(), date)));
                break;


















            case DERBY:
            case IGNITE:
                ctx.visit(dateAddEmulation(date));
                break;

            default:
                ctx.visit(retainTime(function(N_LAST_DAY, getDataType(), date)));
                break;
        }
    }












    // [#11680] Most native functions produce a DATE, discarding the time
    //          component of a TIMESTAMP argument. The time component is
    //          retained by adding the difference in days to the argument.
    private final Field<T> retainTime(Field<?> lastDay) {
        if (getDataType().isTimestamp())
            return new DateAdd<>(date, isub(DSL.day(lastDay), DSL.day(date)), DatePart.DAY);
        else
            return (Field<T>) lastDay;
    }

    // [#11680] Dialects without a native function subtract day(d) - 1 days
    //          to get the first day of the month, then add a month and
    //          subtract a day, retaining any time component.
    private static final <X> Field<X> dateAddEmulation(Field<X> d) {
        return new DateAdd<>(
            new DateAdd<>(
                new DateAdd<>(d, isub(one(), DSL.day(d)), DatePart.DAY),
                one(),
                DatePart.MONTH
            ),
            inline(-1),
            DatePart.DAY
        );
    }

    // -------------------------------------------------------------------------
    // XXX: Query Object Model
    // -------------------------------------------------------------------------

    @Override
    public final Field<T> $arg1() {
        return date;
    }

    @Override
    public final QOM.LastDay<T> $arg1(Field<T> newValue) {
        return $constructor().apply(newValue);
    }

    @Override
    public final Function1<? super Field<T>, ? extends QOM.LastDay<T>> $constructor() {
        return (a1) -> new LastDay<>(a1);
    }

    // -------------------------------------------------------------------------
    // XXX: The Object API
    // -------------------------------------------------------------------------

    @Override
    public boolean equals(Object that) {
        if (that instanceof QOM.LastDay<?> o) {
            return
                Objects.equals($date(), o.$date())
            ;
        }
        else
            return super.equals(that);
    }
}

